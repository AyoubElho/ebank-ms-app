# E-Bank Microservices — Parcours Sécurisé de Demande de Crédit

Travail complémentaire individuel — **Ayoub EL HOUANI**  
Encadrant : **Pr. Mohamed YOUSSFI** — ENSET Mohammedia (2026–2027)

Application E-Bank étendue avec :
- **Dépôt de demande de crédit multi-canal** : Angular **et** Chatbot Telegram via **MCP** (`credit-service`)
- **Tableau de bord conseiller** : compteurs en attente / acceptées / refusées, délai moyen dépôt → décision et filtre par période
- **Apache Kafka (KRaft)** : publication après commit DB (`credit-events`, clé = `reference`, identifiant unique `eventId`)
- **Microservice de notifications idempotent** (`notification-service`)
- **Sécurité Keycloak (OIDC / PKCE S256 + OAuth 2.0 / Spring Security)** appliquée côté serveur sur l'ensemble des microservices (`CLIENT` / `CONSEILLER`)
- **Extension choisie : Journal d'audit (`audit-service`)** — consommateur Kafka indépendant (`audit-group`) conservant l'historique immuable des dépôts et décisions, consultable par référence par le conseiller.

---

## Architecture et rapport

- Schéma d'architecture et séquences Mermaid : [docs/architecture.md](docs/architecture.md)
- Rapport académique PDF : [docs/report/rapport-ebank-credit-ayoub-elhouani.pdf](docs/report/rapport-ebank-credit-ayoub-elhouani.pdf) (source LaTeX : [docs/report/main.tex](docs/report/main.tex))

### Services et ports

| Service | Port | Description |
| :--- | :---: | :--- |
| **angular-front** | `80` | Interface web Angular 22 + Keycloak OIDC PKCE (`http://localhost`) |
| **gateway-service** | `9999` | API Gateway Spring Cloud — bloque `/mcp/**` et `/internal/**` en `403` |
| **discovery-service** | `8761` | Netflix Eureka Server (`http://localhost:8761`) |
| **keycloak** | `8080` | Serveur d'identité OAuth 2.0 / OIDC — realm `ebank-realm` auto-importé (`http://localhost:8080`) |
| **kafka** | `9094` | Broker Apache Kafka 3.9 KRaft (interne `kafka:9092`, externe `localhost:9094`) |
| **ebank-kafka-ui** | `8085` | Interface de visualisation Kafka (`http://localhost:8085`) |
| **credit-service** | `8088` | Demandes de crédit, lien Telegram, MCP Server, producteur Kafka (JWT + H2) |
| **notification-service** | `8089` | Consommateur Kafka `notification-group` idempotent sur `eventId` (JWT + H2) |
| **audit-service** | `8086` | **Extension** : consommateur Kafka indépendant `audit-group` (JWT + H2) |
| **ebank-boot** | `8090` | Agent IA Spring AI (Groq) + Bot Telegram + client MCP (HTTP protégé JWT) |
| **customer-ms** | `8087` | Microservice clients + MCP Server (HTTP protégé JWT) |
| **ebank-service** | `8081` | Microservice comptes bancaires + MCP Server + Feign JWT (HTTP protégé JWT) |

---

## Comptes de démonstration (Keycloak — realm `ebank-realm`)

Les utilisateurs de démonstration sont définis dans [`keycloak/realm-ebank.json`](keycloak/realm-ebank.json) :

| Utilisateur | Rôle |
| :--- | :--- |
| `ayoub` | `CLIENT` |
| `saad` | `CLIENT` |
| `conseiller` | `CONSEILLER` |

> Consultez [`keycloak/realm-ebank.json`](keycloak/realm-ebank.json) en local pour les mots de passe de démonstration (ne pas publier de vrais secrets dans `.env`). Console d'administration Keycloak : `http://localhost:8080`.

---

## Configuration `.env`

Copiez `.env.example` vers `.env` (exclu de Git via `.gitignore`) et renseignez vos variables locales :

```bash
cp .env.example .env
```

Variables attendues : `GROQ_API_KEY`, `TELEGRAM_BOT_TOKEN`, `INTERNAL_MCP_KEY`, `KEYCLOAK_ADMIN`, `KEYCLOAK_ADMIN_PASSWORD`.

---

## Lancement

```bash
# Construire et démarrer les 12 conteneurs
docker compose up -d --build

# Vérifier l'état des conteneurs
docker compose ps

# Arrêter la plateforme
docker compose down
```

> **Note démarrage à froid :** au tout premier lancement avec un volume Kafka vide, si `notification-service` ou `audit-service` s'abonnent au topic `credit-events` avant la création des 3 partitions par `credit-service`, relancez simplement :
> ```bash
> docker compose restart notification-service audit-service
> ```

---

## Configuration Kafka

- **Mode** : KRaft (sans ZooKeeper), image `apache/kafka:3.9.0`
- **Topic** : `credit-events` (3 partitions, facteur de réplication 1)
- **Clé de message** : `reference` de la demande (ex. `CR-2026-536725`) — garantit l'ordre des événements d'un même dossier dans la même partition
- **Format** : JSON pur contenant `eventId` (UUID unique), `eventType` (`CREDIT_CREATED` ou `CREDIT_DECIDED`), `reference`, `clientId`, `clientEmail`, `amount`, `durationMonths`, `channel`, `status`, `motif`, `advisorId`, `createdAt`, `decidedAt`, `occurredAt`
- **Groupes de consommateurs** :
  - `notification-group` (`notification-service`) — traite `CREDIT_DECIDED`, déduplication stricte sur `eventId` (vérification préalable + contrainte `UNIQUE`)
  - `audit-group` (`audit-service`) — traite `CREDIT_CREATED` **et** `CREDIT_DECIDED`, déduplication stricte sur `eventId`
- **Publication** : déclenchée via `TransactionSynchronization.afterCommit()` **après** l'enregistrement en base de données (`acks=all`, `enable.idempotence=true`).

---

## Scénarios de démonstration et de test

### 1. Double dépôt (Angular + Telegram)
1. Connectez-vous sur `http://localhost` avec **`ayoub`**.
2. Ouvrez **Demandes de crédit**, saisissez un montant (ex. `50000` DH) et une durée (`24` mois), cliquez sur **Vérifier et continuer**, puis **Confirmer le dépôt** et notez la référence (`CR-...`).
3. Ouvrez **Telegram** (`/telegram-link`), cliquez sur **Générer un code d'association**, puis envoyez `/link EBK-XXXXXX` au bot Telegram.
4. Sur Telegram, demandez un autre crédit (ex. *« Je souhaite un crédit de 80000 DH sur 36 mois »*). Le bot récapitule et attend votre confirmation explicite (**OUI**).
5. Répondez **OUI** et notez la deuxième référence (`CR-...`).
6. Vérifiez que **les deux demandes** (`ANGULAR` et `TELEGRAM`) apparaissent dans **Demandes de crédit** sur Angular.

### 2. Échange Telegram interrompu avant confirmation
1. Sur Telegram, demandez un crédit (ex. *« Je veux un crédit de 30000 DH sur 12 mois »*).
2. Le bot affiche le récapitulatif et demande confirmation.
3. Répondez **NON** (ou interrompez l'échange).
4. Vérifiez qu'aucune nouvelle demande n'est créée.

### 3. Traitement par le conseiller et tableau de bord
1. Déconnectez-vous puis connectez-vous avec **`conseiller`**.
2. Ouvrez **Tableau de bord** : vérifiez les demandes `ANGULAR` et `TELEGRAM`, les indicateurs KPI et le filtre de période.
3. Traitez la demande (`ACCEPTEE` ou `REFUSEE` avec motif obligatoire). Une seconde décision sur le même dossier renvoie **`409 Conflict`**.
4. Reconnectez-vous en tant que **`ayoub`** et vérifiez le statut ainsi que la notification reçue dans **Notifications**.

### 4. Sécurité, RBAC et isolation client
1. Sans jeton JWT, vérifiez que `GET /CREDIT-SERVICE/api/credits/my`, `GET /EBANK-SERVICE/bankAccounts/`, `GET /CUSTOMER-MS/customers/` et `GET /EBANK-BOOT/chat?query=test` renvoient **`401 Unauthorized`**.
2. Connecté avec **`saad`**, vérifiez que la lecture du dossier de `ayoub` (`GET /CREDIT-SERVICE/api/credits/<REF_AYOUB>`) renvoie **`403 Forbidden`**.
3. Avec **`saad`**, vérifiez que `/dashboard`, `/decision` et `/AUDIT-SERVICE/api/audit` renvoient **`403 Forbidden`**.
4. Vérifiez que les endpoints publics `http://localhost:9999/{CREDIT-SERVICE,EBANK-SERVICE,CUSTOMER-MS}/mcp` renvoient **`403 Forbidden`**.

### 5. Résilience Kafka (arrêt / redémarrage) et idempotence (rejeu)
1. Arrêtez le consommateur de notifications :
   ```bash
   docker compose stop notification-service
   ```
2. En tant que **`conseiller`**, traitez une nouvelle demande de crédit.
3. Redémarrez le consommateur :
   ```bash
   docker compose start notification-service
   ```
4. Vérifiez que **`ayoub`** reçoit bien la notification rattrapée depuis Kafka.
5. Dans le **Tableau de bord**, cliquez sur **Rejouer** sur la demande traitée (republie le même événement avec le **même `eventId`** sur `credit-events`).
6. Vérifiez dans **Notifications** et **Journal d'audit** qu'**aucun doublon** n'est créé.

### 6. Extension — Journal d'audit (`audit-service`)
1. Connecté avec **`conseiller`**, ouvrez **Journal d'audit**.
2. Recherchez une référence (`CR-...`).
3. Vérifiez la trace complète : `CREDIT_CREATED` puis `CREDIT_DECIDED`, canal, conseiller, motif, partition et offset Kafka.

---

## Limites connues

- **Publication post-commit (`afterCommit`)** : évite de publier un événement avant validation en base, mais ne remplace pas un patron *Transactional Outbox* (Debezium / table d'outbox) en cas de panne entre le commit DB et l'envoi Kafka.
- **Outils MCP préexistants** : les outils MCP de `credit-service` filtrent strictement par `clientId` lié au `telegramChatId`, mais l'outil `findAll` préexistant de `customer-ms` (et ceux de `ebank-service`) ne filtrent pas encore par rôle/propriété dans la couche MCP.

---

## Captures d'écran

Toutes les captures ci-dessous sont recadrées et anonymisées (adresses e-mail personnelles, mots de passe et codes temporaires masqués).

### Authentification & Keycloak (`ebank-realm`)
![Page d'accueil publique](docs/report/figures/01-home-login.png)
![Formulaire de connexion Keycloak](docs/report/figures/02-keycloak-login.png)
![Keycloak Admin — Utilisateurs](docs/report/figures/12-keycloak-admin-users.png)
![Keycloak Admin — Client ebank-angular](docs/report/figures/13-keycloak-admin-client.png)
![Keycloak Admin — Rôles CLIENT et CONSEILLER](docs/report/figures/14-keycloak-admin-roles.png)

### Espace Client Angular
![Accueil client authentifié](docs/report/figures/03-client-home.png)
![Dépôt et suivi des demandes de crédit](docs/report/figures/04-client-credits.png)
![Association Telegram par code temporaire](docs/report/figures/05-client-telegram-link.png)
![Notifications Kafka de décision](docs/report/figures/06-client-notifications.png)

### Canaux conversationnels (Telegram MCP & Assistant IA)
![Conversation Telegram réelle avec appel MCP](docs/report/figures/11-telegram-conversation.png)
![Interface Assistant IA](docs/report/figures/15-assistant-ia.png)

### Espace Conseiller & Journal d'audit (Extension)
![Tableau de bord conseiller](docs/report/figures/07-advisor-dashboard.png)
![Journal d'audit Kafka](docs/report/figures/08-advisor-audit-journal.png)

### Supervision de l'infrastructure (Eureka & Kafka UI)
![Registre Netflix Eureka](docs/report/figures/09-eureka-discovery.png)
![Kafka UI — Topic credit-events](docs/report/figures/10-kafka-ui.png)
