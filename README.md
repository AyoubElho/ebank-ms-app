# E-Bank — Gestion Sécurisée des Demandes de Crédit

Plateforme microservices bancaire étendue avec un parcours complet de demande de crédit (dépôt **Angular** et **Telegram via MCP**, décision conseiller motivée, événements **Apache Kafka**, notifications idempotentes, sécurité **Keycloak OIDC / OAuth 2.0**) et l'extension **Journal d'audit**.

| Auteur | Encadrant | Établissement | Année | Rapport PDF |
| :--- | :--- | :--- | :---: | :--- |
| Ayoub EL HOUANI | Pr. Mohamed YOUSSFI | ENSET Mohammedia | 2026–2027 | [Télécharger le rapport](docs/report/rapport-ebank-credit-ayoub-elhouani.pdf) |

---

## Sommaire

- [Architecture globale](#architecture-globale)
- [Services et ports](#services-et-ports)
- [Démarrage rapide](#démarrage-rapide)
- [Comptes de démonstration](#comptes-de-démonstration)
- [Kafka et sécurité](#kafka-et-sécurité)
- [Scénarios de test](#scénarios-de-test)
- [Limites connues](#limites-connues)
- [Captures d'écran](#captures-décran)

---

## Architecture globale

```mermaid
flowchart LR
    subgraph Clients["Canaux utilisateurs"]
        WEB["Navigateur Web\nClient / Conseiller"]
        TG["Application Telegram"]
    end

    subgraph Auth["Identité"]
        KC["Keycloak 26\nRealm: ebank-realm\n:8080"]
    end

    subgraph Edge["Entrée & découverte"]
        ANG["angular-front\nAngular 22 + Nginx\n:80"]
        GW["gateway-service\nSpring Cloud Gateway\n:9999 · bloque /mcp"]
        EUR["discovery-service\nEureka Server\n:8761"]
    end

    subgraph Core["Microservices métier (protégés JWT)"]
        CUST["customer-ms\nClients + MCP\n:8087"]
        EBK["ebank-service\nComptes + Feign + MCP\n:8081"]
        BOT["ebank-boot\nSpring AI + Telegram\nClient MCP · :8090"]
        CRED["credit-service\nREST + MCP + Kafka\nDB H2 · :8088"]
        NOTIF["notification-service\nnotification-group\nDB H2 · :8089"]
        AUDIT["audit-service (Ext.)\naudit-group\nDB H2 · :8086"]
    end

    subgraph Messaging["Apache Kafka"]
        KF[("Kafka KRaft\ncredit-events\n3 partitions · clé = ref\n:9094")]
        KUI["ebank-kafka-ui\n:8085"]
    end

    WEB <-->|OIDC PKCE| KC
    WEB <--> ANG
    ANG -->|Bearer JWT| GW
    GW --> CRED
    GW --> NOTIF
    GW --> AUDIT
    GW --> CUST
    GW --> EBK
    GW --> BOT
    EBK -->|Feign + JWT| CUST

    TG <-->|Long Polling| BOT
    BOT -->|"/internal/telegram-link/bind"| CRED
    BOT -->|MCP Streamable HTTP| CRED
    BOT -->|MCP| CUST
    BOT -->|MCP| EBK

    CRED -.->|JWK Set| KC
    NOTIF -.->|JWK Set| KC
    AUDIT -.->|JWK Set| KC
    CUST -.->|JWK Set| KC
    EBK -.->|JWK Set| KC
    BOT -.->|JWK Set| KC

    CRED -->|afterCommit| KF
    KF -->|CREDIT_DECIDED| NOTIF
    KF -->|CREATED & DECIDED| AUDIT
    KUI --- KF

    GW -.-> EUR
    CRED -.-> EUR
    NOTIF -.-> EUR
    AUDIT -.-> EUR
    CUST -.-> EUR
    EBK -.-> EUR
    BOT -.-> EUR
```

<details>
<summary><strong>Voir le diagramme de séquence complet (dépôts Angular & Telegram, décision conseiller, Kafka)</strong></summary>

```mermaid
sequenceDiagram
    actor C as Client
    participant A as Angular + Keycloak
    participant T as Telegram Bot (ebank-boot)
    participant CR as credit-service (REST + MCP)
    participant K as Kafka (credit-events)
    participant N as notification-service
    participant AU as audit-service (Ext.)
    actor ADV as Conseiller

    Note over C,A: Parcours 1 — Dépôt depuis Angular
    C->>A: Montant, durée + confirmation
    A->>CR: POST /api/credits (Bearer JWT CLIENT)
    CR->>CR: Save DB (EN_ATTENTE, ref=CR-...)
    CR-->>K: CREDIT_CREATED (afterCommit, clé=ref)
    CR-->>A: 201 Created (reference)

    Note over C,T: Parcours 2 — Dépôt depuis Telegram (MCP)
    C->>A: Génère un code unique (/api/telegram-link/code)
    C->>T: /link EBK-XXXXXX
    T->>CR: POST /internal/telegram-link/bind
    CR-->>T: Identité vérifiée liée au chatId
    C->>T: Montant et durée
    T->>CR: MCP checkTelegramLink(chatId)
    T-->>C: Récapitulatif + confirmation (OUI / NON)
    C->>T: OUI
    T->>CR: MCP submitCreditRequest(..., confirmed=true)
    CR->>CR: Save DB (TELEGRAM, EN_ATTENTE)
    CR-->>K: CREDIT_CREATED (afterCommit, clé=ref)
    CR-->>T: Référence CR-...
    K-->>AU: Consomme CREDIT_CREATED (audit-group)

    Note over ADV,AU: Décision conseiller & diffusion
    ADV->>CR: POST /api/credits/{ref}/decision (JWT CONSEILLER)
    CR->>CR: Save DB (ACCEPTEE / REFUSEE + motif)
    CR-->>K: CREDIT_DECIDED (afterCommit, clé=ref)
    K-->>N: notification-group (idempotent eventId)
    K-->>AU: audit-group (idempotent eventId)
    C->>N: GET /api/notifications/my (JWT CLIENT)
```

</details>

---

## Services et ports

| Service | Port | Rôle |
| :--- | :---: | :--- |
| `angular-front` | `80` | Interface web Angular 22 + Nginx ([localhost](http://localhost)) |
| `gateway-service` | `9999` | API Gateway Spring Cloud (bloque `/mcp/**` et `/internal/**` en `403`) |
| `discovery-service` | `8761` | Registre Netflix Eureka ([localhost:8761](http://localhost:8761)) |
| `keycloak` | `8080` | Serveur OIDC / OAuth 2.0 — realm `ebank-realm` ([localhost:8080](http://localhost:8080)) |
| `kafka` | `9094` | Broker Apache Kafka 3.9 KRaft (interne `kafka:9092`) |
| `ebank-kafka-ui` | `8085` | Interface Kafka UI ([localhost:8085](http://localhost:8085)) |
| `credit-service` | `8088` | Demandes de crédit, lien Telegram, MCP Server, producteur Kafka (H2 + JWT) |
| `notification-service` | `8089` | Consommateur Kafka `notification-group` idempotent (H2 + JWT) |
| `audit-service` | `8086` | **Extension** : consommateur Kafka indépendant `audit-group` (H2 + JWT) |
| `ebank-boot` | `8090` | Agent IA Spring AI (Groq) + Bot Telegram + client MCP (HTTP JWT) |
| `customer-ms` | `8087` | Microservice clients + MCP Server (HTTP JWT) |
| `ebank-service` | `8081` | Microservice comptes + MCP Server + Feign JWT (HTTP JWT) |

---

## Démarrage rapide

```bash
# 1. Créer la configuration locale (exclue de Git)
cp .env.example .env
# Renseigner GROQ_API_KEY et TELEGRAM_BOT_TOKEN dans .env

# 2. Construire et démarrer les 12 conteneurs
docker compose up -d --build

# 3. Vérifier l'état des services
docker compose ps
```

> **Démarrage à froid Kafka :** au tout premier lancement sur un volume Kafka vide, si `notification-service` ou `audit-service` s'abonnent avant la création des 3 partitions par `credit-service`, relancez :
> ```bash
> docker compose restart notification-service audit-service
> ```

Arrêter la plateforme : `docker compose down`

---

## Comptes de démonstration

Préconfigurés dans [`keycloak/realm-ebank.json`](keycloak/realm-ebank.json) (realm `ebank-realm`) :

| Utilisateur | Rôle |
| :--- | :--- |
| `ayoub` | `CLIENT` |
| `saad` | `CLIENT` |
| `conseiller` | `CONSEILLER` |

*(Consultez [`keycloak/realm-ebank.json`](keycloak/realm-ebank.json) en local pour les identifiants de test.)*

---

## Kafka et sécurité

**Apache Kafka (`credit-events`)**
- Mode **KRaft** (sans ZooKeeper), **3 partitions**, facteur de réplication `1`.
- **Clé** : `reference` (`CR-YYYY-NNNNNN`) — garantit l'ordre des événements d'un même dossier.
- **Format JSON** : `eventId` (UUID unique), `eventType` (`CREDIT_CREATED` / `CREDIT_DECIDED`), `reference`, `clientId`, `amount`, `durationMonths`, `channel`, `status`, `motif`, `advisorId`, `createdAt`, `decidedAt`, `occurredAt`.
- **Publication** : `TransactionSynchronization.afterCommit()` (`acks=all`, `enable.idempotence=true`).
- **Consommateurs indépendants** :
  - `notification-group` (`notification-service`) : traite `CREDIT_DECIDED` uniquement, idempotent (`existsByEventId` + contrainte `UNIQUE`).
  - `audit-group` (`audit-service`) : trace `CREDIT_CREATED` **et** `CREDIT_DECIDED` avec partition/offset, idempotent sur `eventId`.

**Sécurité (Keycloak + Spring Security OAuth 2.0)**
- **Angular** : OIDC **PKCE S256**, intercepteur `Bearer JWT`, `authGuard` et `roleGuard` (aucune donnée visible avant connexion).
- **Gateway** : bloque publiquement `/CREDIT-SERVICE/mcp/**`, `/CREDIT-SERVICE/internal/**`, `/EBANK-SERVICE/mcp/**` et `/CUSTOMER-MS/mcp/**` (`403`).
- **Backend** : validation JWT côté serveur sur les 6 microservices métier, propagation JWT via OpenFeign (`ebank-service → customer-ms`), isolation stricte par client (`403`) et décision définitive (`409` si déjà traitée).

---

## Scénarios de test

| # | Scénario | Résultat attendu |
| :-: | :--- | :--- |
| 1 | Dépôt Angular (`ayoub` → **Demandes de crédit**) | `201 Created`, référence `CR-...`, statut `EN_ATTENTE` |
| 2 | Dépôt Telegram via MCP (`/link EBK-XXXXXX` → récapitulatif → `OUI`) | Demande `TELEGRAM` créée et visible dans Angular |
| 3 | Échange Telegram interrompu (`NON` avant confirmation) | Aucune demande enregistrée |
| 4 | Traitement conseiller (**Tableau de bord** → décision + motif) | KPIs + délai moyen mis à jour ; seconde décision → `409 Conflict` |
| 5 | Appels sans jeton JWT (`credit`, `ebank`, `customer`, `ebank-boot`) | `401 Unauthorized` |
| 6 | Isolation client (`saad` lit le dossier de `ayoub` / endpoints `CONSEILLER`) | `403 Forbidden` |
| 7 | Accès public Gateway aux chemins `/mcp` | `403 Forbidden` |
| 8 | Résilience (`docker compose stop/start notification-service`) | Notification rattrapée depuis Kafka |
| 9 | Rejeu Kafka (bouton **Rejouer**, même `eventId`) | `0` doublon dans Notifications et Journal d'audit |
| 10 | Extension **Journal d'audit** (`conseiller` → recherche par `reference`) | Trace `CREATED` puis `DECIDED` avec partition/offset |

---

## Limites connues

- **Double écriture `afterCommit()`** : empêche la publication d'une transaction annulée, mais ne remplace pas un patron *Transactional Outbox* (table d'outbox + CDC Debezium) en cas de panne entre le commit DB et l'envoi Kafka.
- **Outils MCP préexistants** : les outils MCP de `credit-service` filtrent strictement par `clientId` vérifié, mais l'outil `findAll` préexistant de `customer-ms` (et ceux de `ebank-service`) n'appliquent pas encore de filtrage par rôle/propriété dans la couche MCP.

---

## Captures d'écran

Toutes les captures sont recadrées et anonymisées (adresses e-mail, mots de passe et codes temporaires masqués).

### Authentification & Keycloak (`ebank-realm`)
| Accueil public | Connexion Keycloak |
| :---: | :---: |
| ![Accueil public](docs/report/figures/01-home-login.png)<br><sub>*Aucune donnée bancaire ni lien privé n'est accessible avant connexion.*</sub> | ![Connexion Keycloak](docs/report/figures/02-keycloak-login.png)<br><sub>*Authentification centralisée OpenID Connect (PKCE S256) sur `ebank-realm`.*</sub> |

| Utilisateurs (`ebank-realm`) | Rôles métier |
| :---: | :---: |
| ![Keycloak Users](docs/report/figures/12-keycloak-admin-users.png)<br><sub>*Comptes de démonstration (`ayoub`, `saad`, `conseiller`) — e-mails masqués.*</sub> | ![Keycloak Roles](docs/report/figures/14-keycloak-admin-roles.png)<br><sub>*Rôles `CLIENT` et `CONSEILLER` appliqués côté serveur via Spring Security.*</sub> |

<p align="center">
  <img src="docs/report/figures/13-keycloak-admin-client.png" width="760" alt="Keycloak Client ebank-angular" /><br>
  <sub>*Configuration OpenID Connect du client public `ebank-angular` (Root URL, Redirect URIs, PKCE).*</sub>
</p>

### Espace Client Angular
| Accueil client | Demandes de crédit |
| :---: | :---: |
| ![Accueil client](docs/report/figures/03-client-home.png)<br><sub>*Navigation filtrée selon le rôle `CLIENT` et badge des notifications non lues.*</sub> | ![Demandes de crédit](docs/report/figures/04-client-credits.png)<br><sub>*Formulaire de dépôt Angular avec étape de confirmation et historique multi-canal.*</sub> |

| Association Telegram | Notifications Kafka |
| :---: | :---: |
| ![Association Telegram](docs/report/figures/05-client-telegram-link.png)<br><sub>*Génération d'un code temporaire à usage unique (15 min) pour lier le compte Telegram.*</sub> | ![Notifications](docs/report/figures/06-client-notifications.png)<br><sub>*Notification de décision consommée via Kafka avec déduplication sur `eventId`.*</sub> |

### Canaux conversationnels (Telegram MCP & Assistant IA)
| Conversation Telegram | Assistant IA (`/bot`) |
| :---: | :---: |
| <img src="docs/report/figures/11-telegram-conversation.png" width="260" alt="Conversation Telegram" /><br><sub>*Liaison `/link` vérifiée et appel MCP réel depuis `@Elhouanin8n_bot` (code et e-mails masqués).*</sub> | ![Assistant IA](docs/report/figures/15-assistant-ia.png)<br><sub>*Réponse streamée de `ebank-boot` (protégé JWT) interrogeant `customer-ms` via MCP.*</sub> |

### Espace Conseiller & Journal d'audit (Extension)
<p align="center">
  <img src="docs/report/figures/07-advisor-dashboard.png" alt="Tableau de bord conseiller" /><br>
  <sub>*Indicateurs consolidés (en attente, acceptées, refusées, délai moyen), filtres période/statut/canal et bouton de rejeu Kafka.*</sub>
</p>

<p align="center">
  <img src="docs/report/figures/08-advisor-audit-journal.png" alt="Journal d'audit" /><br>
  <sub>*Extension `audit-service` (`audit-group`) : trace immuable `CREATED` (`p2:0`) et `DECIDED` (`p2:1`) pour `CR-2026-536725`.*</sub>
</p>

### Supervision (Eureka & Kafka UI)
| Netflix Eureka | Kafka UI (`credit-events`) |
| :---: | :---: |
| ![Eureka](docs/report/figures/09-eureka-discovery.png)<br><sub>*Les 7 microservices Spring Boot enregistrés et à l'état `UP`.*</sub> | ![Kafka UI](docs/report/figures/10-kafka-ui.png)<br><sub>*Topic `credit-events` (3 partitions, mode KRaft) et messages enregistrés.*</sub> |

---

*Documentation détaillée complémentaire : [docs/architecture.md](docs/architecture.md) · Rapport complet : [rapport-ebank-credit-ayoub-elhouani.pdf](docs/report/rapport-ebank-credit-ayoub-elhouani.pdf)*
