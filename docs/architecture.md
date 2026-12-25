# Schéma d'Architecture — E-Bank Crédit

Ce document décrit l'architecture complète de l'application E-Bank étendue avec :
- Un parcours sécurisé de demande de crédit (Angular & Telegram via MCP)
- Authentification et autorisation OAuth 2.0 / OIDC avec **Keycloak**
- Événements asynchrones avec **Apache Kafka** (clé = `reference`, identifiant unique `eventId`)
- Service de notifications idempotent (`notification-service`)
- **Extension choisie : Journal d'audit indépendant** (`audit-service`, groupe Kafka `audit-group`)

## Diagramme d'architecture globale

```mermaid
flowchart LR
    subgraph Clients["Canaux Clients & Conseiller"]
        U_ANG["Client / Conseiller\n(Navigateur Web)"]
        U_TG["Client\n(Application Telegram)"]
    end

    subgraph Auth["Sécurité OIDC / OAuth 2.0"]
        KC["Keycloak 26\nRealm: ebank-realm\n:8080"]
    end

    subgraph Edge["Frontend & Gateway"]
        ANG["angular-front\nNginx + Angular 22\n:80"]
        GW["gateway-service\nSpring Cloud Gateway\n:9999"]
        EUR["discovery-service\nEureka Server\n:8761"]
    end

    subgraph Core["Microservices Métier"]
        CUST["customer-ms\nMCP Server\n:8087"]
        EBK["ebank-service\nMCP Server\n:8081"]
        BOT["ebank-boot\nAgent IA + Telegram Bot\nMCP Client :8090"]
        CRED["credit-service\nMCP Server + REST + Kafka Producer\nDB H2 :8088"]
        NOTIF["notification-service\nKafka Consumer (notification-group)\nDB H2 :8089"]
        AUDIT["audit-service (Extension)\nKafka Consumer (audit-group)\nDB H2 :8086"]
    end

    subgraph Broker["Messaging"]
        KF[("Apache Kafka KRaft\nTopic: credit-events\nKey: reference :9094")]
        KUI["Kafka UI\n:8085"]
    end

    U_ANG <-->|OIDC Login + PKCE\nJWT Access Token| KC
    U_ANG <--> ANG
    ANG -->|/CREDIT-SERVICE, /NOTIFICATION-SERVICE,\n/AUDIT-SERVICE + Bearer JWT| GW
    GW -->|Route REST API\n(MCP /mcp bloqué 403)| CRED
    GW --> NOTIF
    GW --> AUDIT
    GW --> CUST
    GW --> EBK
    GW --> BOT

    U_TG <-->|Long Polling\n/link CODE & crédit| BOT
    BOT -->|1. /internal/telegram-link/bind\n+ X-Internal-Service-Key| CRED
    BOT -->|2. MCP Streamable HTTP\ncheckTelegramLink, submitCreditRequest,\ngetMyCreditRequests| CRED
    BOT -->|MCP| CUST
    BOT -->|MCP| EBK

    CRED -.->|Validation JWT\nJWK Set| KC
    NOTIF -.->|Validation JWT\nJWK Set| KC
    AUDIT -.->|Validation JWT\nJWK Set| KC

    CRED -->|Après commit DB\nCREDIT_CREATED / CREDIT_DECIDED| KF
    KF -->|notification-group\nCREDIT_DECIDED (idempotent eventId)| NOTIF
    KF -->|audit-group\nCREDIT_CREATED & CREDIT_DECIDED\n(idempotent eventId)| AUDIT
    KUI --- KF

    CUST -.-> EUR
    EBK -.-> EUR
    CRED -.-> EUR
    NOTIF -.-> EUR
    AUDIT -.-> EUR
    BOT -.-> EUR
    GW -.-> EUR
```

## Séquence des deux parcours de dépôt

```mermaid
sequenceDiagram
    actor C as Client
    participant A as Angular + Keycloak
    participant T as Telegram Bot (ebank-boot)
    participant CR as credit-service (MCP + REST + DB)
    participant K as Kafka (credit-events)
    participant N as notification-service
    participant AU as audit-service (Extension)
    actor ADV as Conseiller

    Note over C,A: Parcours 1 : Dépôt depuis Angular
    C->>A: Saisie montant & durée + confirmation
    A->>CR: POST /api/credits (Bearer JWT CLIENT)
    CR->>CR: Save DB (status=EN_ATTENTE, ref=CR-...)
    CR-->>K: Publish CREDIT_CREATED (afterCommit, key=ref)
    CR-->>A: 201 Created (reference)

    Note over C,T: Parcours 2 : Dépôt depuis Telegram via MCP
    C->>A: Génère code unique (/api/telegram-link/code)
    C->>T: /link EBK-XXXXXX
    T->>CR: POST /internal/telegram-link/bind
    CR-->>T: Identité vérifiée liée au chatId
    C->>T: "Crédit de 50000 DH sur 24 mois"
    T->>CR: MCP checkTelegramLink(chatId)
    T-->>C: Récapitulatif + demande confirmation (OUI/NON)
    C->>T: "OUI"
    T->>CR: MCP submitCreditRequest(chatId, amount, duration, confirmed=true)
    CR->>CR: Save DB (channel=TELEGRAM, status=EN_ATTENTE)
    CR-->>K: Publish CREDIT_CREATED (afterCommit, key=ref)
    CR-->>T: Référence CR-...

    K-->>AU: Consume CREDIT_CREATED (audit-group)

    Note over ADV,N: Décision du conseiller & notifications
    ADV->>CR: POST /api/credits/{ref}/decision (Bearer JWT CONSEILLER)
    CR->>CR: Save DB (ACCEPTEE/REFUSEE + motif)
    CR-->>K: Publish CREDIT_DECIDED (afterCommit, key=ref)
    K-->>N: Consume CREDIT_DECIDED (notification-group, idempotent eventId)
    K-->>AU: Consume CREDIT_DECIDED (audit-group, idempotent eventId)
    C->>N: GET /api/notifications/my (Bearer JWT CLIENT)
```

## Sécurité et contrôle d'accès côté serveur

| Endpoint | Rôle requis | Règle d'autorisation |
| :--- | :--- | :--- |
| `POST /CREDIT-SERVICE/api/credits` | `CLIENT` | `clientId` extrait du JWT (`preferred_username`) |
| `GET /CREDIT-SERVICE/api/credits/my` | `CLIENT` | Uniquement ses propres demandes |
| `GET /CREDIT-SERVICE/api/credits/{ref}` | `CLIENT` ou `CONSEILLER` | `403` si un client demande le dossier d'un autre client |
| `GET /CREDIT-SERVICE/api/credits` | `CONSEILLER` | Toutes les demandes (filtres statut, canal, période) |
| `GET /CREDIT-SERVICE/api/credits/dashboard` | `CONSEILLER` | KPIs + délai moyen + filtre période |
| `POST /CREDIT-SERVICE/api/credits/{ref}/decision` | `CONSEILLER` | Motif obligatoire, décision définitive (`409` si déjà traitée) |
| `POST /CREDIT-SERVICE/api/credits/{ref}/replay-event` | `CONSEILLER` | Rejoue le dernier événement (même `eventId`) pour tester l'idempotence |
| `POST /CREDIT-SERVICE/api/telegram-link/code` | `CLIENT` | Code unique valable 15 min lié au JWT |
| `GET /NOTIFICATION-SERVICE/api/notifications/my` | `CLIENT` | Uniquement ses propres notifications |
| `POST /NOTIFICATION-SERVICE/api/notifications/{id}/read` | `CLIENT` | `403` si notification d'un autre client |
| `GET /AUDIT-SERVICE/api/audit/**` | `CONSEILLER` | Journal d'audit filtrable par référence |
| `/CREDIT-SERVICE/mcp/**` & `/internal/**` | Interne Docker | Bloqué `403` sur la Gateway publique |
