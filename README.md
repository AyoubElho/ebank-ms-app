# E-Bank Microservices — Gestion des Demandes de Crédit

Travail complémentaire individuel — **Ayoub EL HOUANI**  
Encadrant : **Pr. Mohamed YOUSSFI** — ENSET Mohammedia (2026–2027)

Extension de la plateforme bancaire distribuée **E-Bank** ajoutant un parcours complet de demande de crédit, du dépôt par le client jusqu'à la décision du conseiller.

---

## Fonctionnalités principales

- **Demandes de crédit (`credit-service`)** : dépôt avec validation métier, génération d'une référence unique (`CR-YYYY-NNNNNN`), statut initial `EN_ATTENTE`, décision définitive (`ACCEPTEE` ou `REFUSEE`) avec motif obligatoire (`409 Conflict` si déjà traitée).
- **Double canal de dépôt** :
  - **Application Angular** : saisie montant/durée, récapitulatif et confirmation explicite avant enregistrement.
  - **Chatbot Telegram via MCP** : association du compte Telegram par code temporaire (`/link EBK-XXXXXX`), collecte conversationnelle, récapitulatif et attente d'une confirmation explicite (`OUI`) avant appel à l'outil MCP `submitCreditRequest`.
- **Tableau de bord conseiller** : compteurs consolidés (en attente, acceptées, refusées), répartition par canal (`ANGULAR` / `TELEGRAM`), délai moyen entre le dépôt et la décision, et filtres par période, statut et canal.
- **Architecture événementielle (Apache Kafka)** : publication sur le topic `credit-events` (clé = `reference`, `eventId` unique) après enregistrement en base (`afterCommit()`).
- **Notifications idempotentes (`notification-service`)** : consommation des événements `CREDIT_DECIDED`, stockage sans doublon (contrôle `eventId` + contrainte `UNIQUE`) et consultation dans Angular avec compteur de messages non lus.
- **Extension — Journal d'audit (`audit-service`)** : consommateur Kafka indépendant (`audit-group`) conservant l'historique immuable des dépôts et des décisions (avec partition et offset), consultable et filtrable par référence.
- **Authentification & droits (Keycloak)** : connexion OpenID Connect (PKCE S256) côté Angular et validation OAuth 2.0 / RBAC côté serveur (`CLIENT` / `CONSEILLER`).

---

## Architecture et documentation

- Schéma d'architecture et séquences Mermaid : [docs/architecture.md](docs/architecture.md)
- Rapport académique PDF : [docs/report/rapport-ebank-credit-ayoub-elhouani.pdf](docs/report/rapport-ebank-credit-ayoub-elhouani.pdf) (source LaTeX : [docs/report/main.tex](docs/report/main.tex))

### Services et ports

| Service | Port | Rôle |
| :--- | :---: | :--- |
| **angular-front** | `80` | Interface web Angular 22 + Nginx (`http://localhost`) |
| **gateway-service** | `9999` | API Gateway Spring Cloud (`http://localhost:9999`) |
| **discovery-service** | `8761` | Registre de services Netflix Eureka (`http://localhost:8761`) |
| **keycloak** | `8080` | Serveur d'identité OIDC — realm `ebank-realm` (`http://localhost:8080`) |
| **kafka** | `9094` | Broker Apache Kafka 3.9 KRaft (`kafka:9092` interne, `localhost:9094` externe) |
| **ebank-kafka-ui** | `8085` | Visualisation des topics, partitions et messages (`http://localhost:8085`) |
| **credit-service** | `8088` | Demandes de crédit, lien Telegram, outils MCP et producteur Kafka |
| **notification-service** | `8089` | Consommateur Kafka `notification-group` (notifications client idempotentes) |
| **audit-service** | `8086` | **Extension** : consommateur Kafka indépendant `audit-group` |
| **ebank-boot** | `8090` | Agent IA Spring AI (Groq) + Bot Telegram (client MCP) |
| **customer-ms** | `8087` | Gestion des clients (REST + serveur MCP) |
| **ebank-service** | `8081` | Gestion des comptes bancaires (REST + OpenFeign + serveur MCP) |

---

## Démarrage rapide

### 1. Prérequis
- Docker et Docker Compose
- Clés API Groq et Bot Telegram (pour le chatbot IA / Telegram)

### 2. Configuration `.env`
```bash
cp .env.example .env
```
Renseignez `GROQ_API_KEY` et `TELEGRAM_BOT_TOKEN` dans `.env` (fichier ignoré par Git).

### 3. Lancement
```bash
docker compose up -d --build
docker compose ps
```

Arrêt :
```bash
docker compose down
```

### 4. Comptes de démonstration (`ebank-realm`)
Les utilisateurs préconfigurés sont définis dans [`keycloak/realm-ebank.json`](keycloak/realm-ebank.json) :

| Utilisateur | Rôle | Usage |
| :--- | :--- | :--- |
| `ayoub` | `CLIENT` | Dépôt Angular/Telegram, suivi de ses demandes et notifications |
| `saad` | `CLIENT` | Vérification de l'isolation entre clients |
| `conseiller` | `CONSEILLER` | Tableau de bord, décisions motivées, rejeu Kafka et journal d'audit |

*(Les mots de passe de démonstration se trouvent en local dans `keycloak/realm-ebank.json`.)*

---

## Fonctionnement Kafka et MCP

### Apache Kafka
- **Topic** : `credit-events` (3 partitions, mode KRaft sans ZooKeeper)
- **Clé de partitionnement** : `reference` de la demande (ordonnancement garanti par dossier)
- **Événements JSON** : `CREDIT_CREATED` et `CREDIT_DECIDED`, chacun identifié par un `eventId` (UUID)
- **Groupes de consommateurs** :
  - `notification-group` (`notification-service`) : consomme uniquement `CREDIT_DECIDED`
  - `audit-group` (`audit-service`) : consomme `CREDIT_CREATED` et `CREDIT_DECIDED`

> **Démarrage à froid :** si `notification-service` ou `audit-service` démarrent avant la création des 3 partitions par `credit-service`, relancez :
> ```bash
> docker compose restart notification-service audit-service
> ```

### Outils MCP (`credit-service`)
- `checkTelegramLink(telegramChatId)` — vérifie l'association au compte E-Bank
- `linkTelegramAccount(code, telegramChatId)` — lie le chat Telegram via un code temporaire
- `submitCreditRequest(telegramChatId, amount, durationMonths, confirmed)` — enregistre uniquement si `confirmed = true`
- `getMyCreditRequests(telegramChatId)` — liste les demandes du client lié

---

## Scénarios de démonstration

1. **Dépôt multi-canal** : déposer une demande depuis Angular (`Demandes de crédit`), lier Telegram (`Telegram` → `/link EBK-XXXXXX`), déposer une deuxième demande via le bot en confirmant par `OUI`, puis retrouver les deux demandes dans Angular.
2. **Annulation Telegram** : demander un crédit sur Telegram puis répondre `NON` (ou interrompre avant confirmation) → aucune demande créée.
3. **Décision conseiller & tableau de bord** : connecté en `conseiller`, traiter la demande Telegram avec un motif obligatoire → vérifier la mise à jour des compteurs, du délai moyen et de la notification reçue côté client.
4. **Résilience & idempotence Kafka** : arrêter `notification-service`, traiter une demande, redémarrer le service (notification rattrapée), puis cliquer sur **Rejouer** → aucun doublon dans les notifications ni dans l'audit.
5. **Journal d'audit (Extension)** : dans **Journal d'audit**, rechercher une référence (`CR-...`) pour visualiser l'historique complet (`CREDIT_CREATED` → `CREDIT_DECIDED`, partition et offset).
6. **Contrôle d'accès** : vérifier les réponses `401` sans jeton JWT et `403` lorsqu'un client tente d'accéder au dossier d'un autre client, au tableau de bord, aux décisions, à l'audit ou aux endpoints `/mcp` via la Gateway.

---

## Captures d'écran

Toutes les captures ci-dessous sont recadrées et anonymisées.

### Application client & conseiller
![Page d'accueil publique](docs/report/figures/01-home-login.png)
![Accueil client authentifié](docs/report/figures/03-client-home.png)
![Dépôt et suivi des demandes de crédit](docs/report/figures/04-client-credits.png)
![Association Telegram par code temporaire](docs/report/figures/05-client-telegram-link.png)
![Notifications Kafka de décision](docs/report/figures/06-client-notifications.png)
![Tableau de bord conseiller](docs/report/figures/07-advisor-dashboard.png)
![Journal d'audit Kafka](docs/report/figures/08-advisor-audit-journal.png)

### Canaux conversationnels (Telegram MCP & Assistant IA)
![Conversation Telegram réelle avec appel MCP](docs/report/figures/11-telegram-conversation.png)
![Interface Assistant IA](docs/report/figures/15-assistant-ia.png)

### Infrastructure & authentification
![Registre Netflix Eureka](docs/report/figures/09-eureka-discovery.png)
![Kafka UI — Topic credit-events](docs/report/figures/10-kafka-ui.png)
![Formulaire de connexion Keycloak](docs/report/figures/02-keycloak-login.png)
![Keycloak Admin — Utilisateurs](docs/report/figures/12-keycloak-admin-users.png)
![Keycloak Admin — Client ebank-angular](docs/report/figures/13-keycloak-admin-client.png)
![Keycloak Admin — Rôles CLIENT et CONSEILLER](docs/report/figures/14-keycloak-admin-roles.png)
