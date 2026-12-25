import { Component, inject } from '@angular/core';
import { RouterLink } from '@angular/router';
import { AuthService } from '../services/auth.service';

@Component({
  selector: 'app-home',
  standalone: true,
  imports: [RouterLink],
  template: `
    <div class="container">
      @if (!auth.authenticated()) {
        <div class="row g-5 align-items-start py-md-4">
          <div class="col-lg-6">
            <h1 class="fw-semibold mb-3" style="font-size: 2.25rem; letter-spacing: -0.025em; line-height: 1.15;">
              Gestion sécurisée des demandes de crédit
            </h1>
            <p class="mb-4" style="color: var(--eb-ink-secondary); max-width: 52ch; line-height: 1.6;">
              Déposez une demande depuis l'espace client Angular ou via le chatbot Telegram connecté par MCP.
              Chaque dépôt et décision est tracé dans Kafka, notifié sans doublon et historisé dans le journal d'audit.
            </p>

            @if (auth.initError()) {
              <div class="eb-notice eb-notice-pending mb-4">
                <span><i class="bi bi-exclamation-triangle me-2"></i>{{ auth.initError() }}</span>
              </div>
            }

            <div class="d-flex flex-wrap gap-2">
              <button class="eb-btn-primary px-4 py-2" (click)="login()">
                Se connecter
              </button>
            </div>
          </div>

          <div class="col-lg-6">
            <div class="eb-surface overflow-hidden">
              <div class="px-3 py-2 border-bottom" style="background: var(--eb-surface-muted);">
                <span class="small fw-semibold" style="color: var(--eb-ink-secondary);">
                  Comptes de démonstration (realm <span class="eb-mono">ebank-realm</span>)
                </span>
              </div>
              <table class="eb-table">
                <thead>
                  <tr>
                    <th>Utilisateur</th>
                    <th>Mot de passe</th>
                    <th>Rôle</th>
                  </tr>
                </thead>
                <tbody>
                  <tr>
                    <td class="eb-mono fw-medium">ayoub</td>
                    <td class="eb-mono" style="color: var(--eb-ink-secondary);">ayoub123</td>
                    <td><span class="eb-status eb-status-accepted">CLIENT</span></td>
                  </tr>
                  <tr>
                    <td class="eb-mono fw-medium">saad</td>
                    <td class="eb-mono" style="color: var(--eb-ink-secondary);">saad123</td>
                    <td><span class="eb-status eb-status-accepted">CLIENT</span></td>
                  </tr>
                  <tr>
                    <td class="eb-mono fw-medium">conseiller</td>
                    <td class="eb-mono" style="color: var(--eb-ink-secondary);">conseiller123</td>
                    <td><span class="eb-status eb-status-pending">CONSEILLER</span></td>
                  </tr>
                </tbody>
              </table>
            </div>
          </div>
        </div>
      } @else {
        <div class="eb-page-header">
          <div>
            <h1 class="eb-page-title">Bienvenue, {{ auth.fullName() }}</h1>
            <p class="eb-page-subtitle">
              Session active pour <span class="eb-mono">{{ auth.username() }}</span>
              @if (auth.email()) {
                — {{ auth.email() }}
              }
            </p>
          </div>
          <span class="eb-status eb-status-accepted">{{ auth.roles()[0] || 'USER' }}</span>
        </div>

        <div class="eb-surface overflow-hidden">
          <table class="eb-table">
            <thead>
              <tr>
                <th>Espace</th>
                <th>Description</th>
                <th class="text-end">Action</th>
              </tr>
            </thead>
            <tbody>
              @if (auth.isClient()) {
                <tr>
                  <td class="fw-semibold">Demandes de crédit</td>
                  <td style="color: var(--eb-ink-secondary);">Déposer une demande Angular et suivre vos demandes Angular et Telegram.</td>
                  <td class="text-end"><a routerLink="/credits" class="eb-btn-primary text-decoration-none py-1 px-3">Ouvrir</a></td>
                </tr>
                <tr>
                  <td class="fw-semibold">Association Telegram</td>
                  <td style="color: var(--eb-ink-secondary);">Générer un code unique pour relier votre compte au bot Telegram (MCP).</td>
                  <td class="text-end"><a routerLink="/telegram-link" class="eb-btn-secondary text-decoration-none py-1 px-3">Gérer</a></td>
                </tr>
                <tr>
                  <td class="fw-semibold">Notifications</td>
                  <td style="color: var(--eb-ink-secondary);">Consulter les décisions reçues via Kafka (garantie sans doublon).</td>
                  <td class="text-end"><a routerLink="/notifications" class="eb-btn-secondary text-decoration-none py-1 px-3">Consulter</a></td>
                </tr>
              }
              @if (auth.isConseiller()) {
                <tr>
                  <td class="fw-semibold">Tableau de bord Conseiller</td>
                  <td style="color: var(--eb-ink-secondary);">Indicateurs par période, traitement motivé des dossiers et rejeu Kafka.</td>
                  <td class="text-end"><a routerLink="/advisor" class="eb-btn-primary text-decoration-none py-1 px-3">Ouvrir</a></td>
                </tr>
                <tr>
                  <td class="fw-semibold">Journal d'audit</td>
                  <td style="color: var(--eb-ink-secondary);">Historique immuable des événements Kafka (groupe indépendant <span class="eb-mono">audit-group</span>).</td>
                  <td class="text-end"><a routerLink="/audit" class="eb-btn-secondary text-decoration-none py-1 px-3">Rechercher</a></td>
                </tr>
              }
              <tr>
                <td class="fw-semibold">Comptes bancaires</td>
                <td style="color: var(--eb-ink-secondary);">Liste des comptes gérés par <span class="eb-mono">ebank-service</span>.</td>
                <td class="text-end"><a routerLink="/accounts" class="eb-btn-secondary text-decoration-none py-1 px-3">Voir</a></td>
              </tr>
            </tbody>
          </table>
        </div>
      }
    </div>
  `
})
export class Home {
  auth = inject(AuthService);

  login(): void {
    this.auth.login();
  }
}
