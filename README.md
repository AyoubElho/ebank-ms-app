# E-Bank Microservices — Parcours Sécurisé de Demande de Crédit

Travail complémentaire en groupe — **Pr. Mohamed YOUSSFI (ENSET)**

Application E-Bank complétée avec :
- **Dépôt de demande de crédit multi-canal** : Angular **et** Chatbot Telegram via **MCP** (`credit-service`)
- **Tableau de bord conseiller** : compteurs en attente / acceptées / refusées, délai moyen dépôt → décision, filtre sur la période
- **Apache Kafka** : publication après commit DB (`credit-events`, clé = `reference`, identifiant unique `eventId`)
- **Microservice de notifications idempotent** (`notification-service`)
- **Sécurité Keycloak (OIDC + OAuth 2.0 / Spring Security)** avec contrôle d'accès côté serveur (`CLIENT` / `CONSEILLER`)
- **Extension choisie : Journal d'audit (`audit-service`)** — consommateur Kafka indépendant (`audit-group`) conservant l'historique immuable des dépôts et décisions, consultable par référence par le conseiller.

---

## Architecture

Voir le schéma complet (diagrammes Mermaid de l'architecture et des séquences) dans [docs/architecture.md](docs/architecture.md).

### Services et ports

| Service | Port | Description |
| :--- | :---: | :--- |
| **angular-front** | `80` | Interface web Angular 22 + Keycloak OIDC (http://localhost) |
| **gateway-service** | `9999` | API Gateway Spring Cloud (bloque `/mcp` et `/internal`) |
| **discovery-service** | `8761` | Eureka Server (http://localhost:8761) |
| **keycloak** | `8080` | Serveur d'identité OAuth2/OIDC — realm `ebank-realm` auto-importé (http://localhost:8080) |
| **kafka** | `9094` | Broker Apache Kafka KRaft (interne `kafka:9092`, externe `localhost:9094`) |
| **kafka-ui** | `8085` | Interface de visualisation Kafka (http://localhost:8085) |
| **credit-service** | `8088` | Microservice demandes de crédit + lien Telegram + MCP Server + Producteur Kafka |
| **notification-service** | `8089` | Consommateur Kafka `notification-group` idempotent (`eventId`) |
| **audit-service** | `8086` | **Extension** : consommateur Kafka indépendant `audit-group` (Journal d'audit) |
| **ebank-boot** | `8090` | Agent IA Spring AI (Groq) + Bot Telegram (MCP Client) |
| **customer-ms** | `8087` | Microservice clients (MCP Server) |
| **ebank-service** | `8081` | Microservice comptes bancaires (MCP Server) |

---

## Comptes de démonstration (Keycloak — realm `ebank-realm`)

| Utilisateur | Mot de passe | Rôle | Email |
| :--- | :--- | :--- | :--- |
| `ayoub` | `ayoub123` | `CLIENT` | `ayoub@gmail.com` |
| `saad` | `saad123` | `CLIENT` | `saad@gmail.com` |
| `conseiller` | `conseiller123` | `CONSEILLER` | `conseiller@ebank.ma` |

Console d'administration Keycloak : `http://localhost:8080` (`admin` / `admin`).

---

## Configuration `.env`

Copiez `.env.example` vers `.env` et renseignez vos clés :

```env
GROQ_API_KEY=your_groq_api_key_here
TELEGRAM_BOT_TOKEN=your_telegram_bot_token_here
INTERNAL_MCP_KEY=ebank-internal-mcp-secret-2026
KEYCLOAK_ADMIN=admin
KEYCLOAK_ADMIN_PASSWORD=admin
```

---

## Lancement

```bash
docker compose up -d --build
```

Vérifiez l'état des conteneurs :

```bash
docker compose ps
```

Arrêt :

```bash
docker compose down
```

---

## Configuration Kafka

- **Mode** : KRaft (sans ZooKeeper), image `apache/kafka:3.9.0`
- **Topic** : `credit-events` (3 partitions, réplication 1)
- **Clé de message** : `reference` de la demande (ex. `CR-2026-123456`)
- **Format** : JSON contenant un `eventId` (UUID unique), `eventType` (`CREDIT_CREATED` ou `CREDIT_DECIDED`), `reference`, `clientId`, `amount`, `durationMonths`, `channel`, `status`, `motif`, `advisorId`, `createdAt`, `decidedAt`, `occurredAt`
- **Groupes de consommateurs** :
  - `notification-group` (`notification-service`) — traite `CREDIT_DECIDED`, déduplication stricte sur `eventId` (contrainte `UNIQUE` en base + vérification préalable)
  - `audit-group` (`audit-service`) — traite `CREDIT_CREATED` **et** `CREDIT_DECIDED`, déduplication stricte sur `eventId`
- **Publication** : déclenchée via `TransactionSynchronization.afterCommit()` **après** l'enregistrement en base de données.

---

## Scénarios de démonstration et de test

### 1. Double dépôt (Angular + Telegram)
1. Connectez-vous sur `http://localhost` avec **`ayoub` / `ayoub123`**.
2. Allez dans **Mes crédits**, saisissez un montant (ex. `50000` DH) et une durée (`24` mois), **confirmez** le dépôt et notez la référence (`CR-...`).
3. Allez dans **Lier Telegram**, cliquez sur **Générer un code d'association**, puis envoyez `/link EBK-XXXXXX` au bot Telegram.
4. Sur Telegram, demandez un autre crédit (ex. *"Je souhaite un crédit de 80000 DH sur 36 mois"*). Le bot récapitule et attend votre confirmation explicite (**OUI**).
5. Répondez **OUI** et notez la deuxième référence (`CR-...`).
6. Vérifiez que **les deux demandes** (canaux `ANGULAR` et `TELEGRAM`) apparaissent dans **Mes crédits** sur Angular.

### 2. Échange Telegram interrompu avant confirmation
1. Sur Telegram, écrivez *"Je veux un crédit de 30000 DH sur 12 mois"*.
2. Le bot affiche le récapitulatif et demande confirmation.
3. Répondez **NON** (ou ne confirmez pas).
4. Vérifiez dans Angular (**Mes crédits** et **Tableau de bord**) qu'aucune nouvelle demande n'a été créée.

### 3. Traitement par le conseiller et tableau de bord
1. Déconnectez-vous puis connectez-vous avec **`conseiller` / `conseiller123`**.
2. Ouvrez **Tableau de bord** : vérifiez la présence des deux demandes (`ANGULAR` et `TELEGRAM`), les KPIs et le filtre de période.
3. Traitez la demande issue de **Telegram** (`ACCEPTEE` ou `REFUSEE` avec un motif obligatoire).
4. Vérifiez la mise à jour immédiate des compteurs et du **délai moyen**.
5. Reconnectez-vous en tant que **`ayoub`** et vérifiez la décision et la notification reçue.

### 4. Sécurité RBAC et isolation client
1. Connecté avec **`saad` / `saad123`**, tentez d'accéder à la demande de `ayoub` via l'API (`GET /CREDIT-SERVICE/api/credits/<REF_AYOUB>`) → **`403 Forbidden`**.
2. Tentez d'accéder au tableau de bord (`GET /CREDIT-SERVICE/api/credits/dashboard`) ou de prendre une décision (`POST /CREDIT-SERVICE/api/credits/<REF>/decision`) avec le token de `saad` → **`403 Forbidden`**.
3. Vérifiez que `http://localhost:9999/CREDIT-SERVICE/mcp` renvoie **`403 Forbidden`** depuis l'extérieur.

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
5. Dans le **Tableau de bord conseiller**, cliquez sur **Rejouer** sur la demande traitée (republie exactement le même événement avec le **même `eventId`** sur `credit-events`).
6. Vérifiez dans **Notifications** (client) et **Journal d'audit** (conseiller) qu'**aucun doublon** n'a été créé.

### 6. Extension — Journal d'audit (`audit-service`)
1. Connecté avec **`conseiller`**, ouvrez **Journal d'audit**.
2. Recherchez une référence (`CR-...`).
3. Vérifiez la trace complète : événement `CREDIT_CREATED` puis `CREDIT_DECIDED`, canal, conseiller, motif, partition et offset Kafka.

---

## Captures d'écran

Toutes les captures ci-dessous sont recadrées et anonymisées (mots de passe et codes temporaires masqués). Le rapport académique complet est disponible dans [`docs/report/main.pdf`](docs/report/main.pdf) (source LaTeX : [`docs/report/main.tex`](docs/report/main.tex)).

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
