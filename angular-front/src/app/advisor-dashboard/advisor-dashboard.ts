import { Component, OnInit, inject, signal } from '@angular/core';
import { DatePipe, DecimalPipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { CreditApiService } from '../services/credit-api.service';
import { CreditRequest, CreditStatus, DashboardStats, SubmissionChannel } from '../model/credit.model';

@Component({
  selector: 'app-advisor-dashboard',
  standalone: true,
  imports: [FormsModule, DecimalPipe, DatePipe],
  template: `
    <div class="container">
      <div class="eb-page-header">
        <div>
          <h1 class="eb-page-title">Tableau de bord Conseiller</h1>
          <p class="eb-page-subtitle">Indicateurs et traitement des demandes issues d'Angular et de Telegram.</p>
        </div>
        <button class="eb-btn-secondary" (click)="refresh()">
          <i class="bi bi-arrow-clockwise me-1"></i>Actualiser
        </button>
      </div>

      @if (errorMsg()) {
        <div class="eb-notice eb-notice-error mb-3">
          <span>{{ errorMsg() }}</span>
          <button type="button" class="btn-close btn-sm" (click)="errorMsg.set(null)" aria-label="Fermer"></button>
        </div>
      }
      @if (successMsg()) {
        <div class="eb-notice eb-notice-success mb-3">
          <span>{{ successMsg() }}</span>
          <button type="button" class="btn-close btn-sm" (click)="successMsg.set(null)" aria-label="Fermer"></button>
        </div>
      }

      <!-- Barre KPI sobre en une seule surface divisée -->
      @if (stats()) {
        <section class="eb-kpi-strip mb-4" aria-label="Indicateurs de crédit">
          <div class="eb-kpi-cell">
            <div class="eb-kpi-label">En attente</div>
            <div class="eb-kpi-value" style="color: var(--eb-status-pending);">{{ stats()!.pendingCount }}</div>
            <div class="eb-kpi-meta eb-num">Sur {{ stats()!.totalCount }} demande(s)</div>
          </div>
          <div class="eb-kpi-cell">
            <div class="eb-kpi-label">Acceptées</div>
            <div class="eb-kpi-value" style="color: var(--eb-status-accepted);">{{ stats()!.acceptedCount }}</div>
            <div class="eb-kpi-meta">Décision définitive</div>
          </div>
          <div class="eb-kpi-cell">
            <div class="eb-kpi-label">Refusées</div>
            <div class="eb-kpi-value" style="color: var(--eb-status-refused);">{{ stats()!.refusedCount }}</div>
            <div class="eb-kpi-meta">Motif consigné</div>
          </div>
          <div class="eb-kpi-cell">
            <div class="eb-kpi-label">Délai moyen de décision</div>
            <div class="eb-kpi-value">{{ stats()!.averageDecisionDelayFormatted }}</div>
            <div class="eb-kpi-meta eb-num">
              Angular : {{ stats()!.angularCount }} · Telegram : {{ stats()!.telegramCount }}
            </div>
          </div>
        </section>
      }

      <!-- Filtres -->
      <section class="eb-surface p-3 mb-4">
        <div class="row g-2 align-items-end">
          <div class="col-md-3">
            <label class="form-label" for="fromDate">Déposées du</label>
            <input id="fromDate" type="date" class="form-control form-control-sm" [(ngModel)]="fromDate" />
          </div>
          <div class="col-md-3">
            <label class="form-label" for="toDate">Au</label>
            <input id="toDate" type="date" class="form-control form-control-sm" [(ngModel)]="toDate" />
          </div>
          <div class="col-md-2">
            <label class="form-label" for="statusFilter">Statut</label>
            <select id="statusFilter" class="form-select form-select-sm" [(ngModel)]="filterStatus">
              <option value="">Tous</option>
              <option value="EN_ATTENTE">En attente</option>
              <option value="ACCEPTEE">Acceptée</option>
              <option value="REFUSEE">Refusée</option>
            </select>
          </div>
          <div class="col-md-2">
            <label class="form-label" for="channelFilter">Canal</label>
            <select id="channelFilter" class="form-select form-select-sm" [(ngModel)]="filterChannel">
              <option value="">Tous</option>
              <option value="ANGULAR">Angular</option>
              <option value="TELEGRAM">Telegram</option>
            </select>
          </div>
          <div class="col-md-2 d-flex gap-2">
            <button class="eb-btn-primary py-1 flex-fill" (click)="refresh()">Filtrer</button>
            <button class="eb-btn-secondary py-1 px-2" (click)="resetFilters()" title="Réinitialiser">Reset</button>
          </div>
        </div>
      </section>

      <!-- Panneau de décision -->
      @if (selectedForDecision()) {
        <section class="eb-surface p-4 mb-4" style="border-color: var(--eb-accent);">
          <div class="d-flex justify-content-between align-items-baseline flex-wrap gap-2 mb-3">
            <h2 class="eb-section-title">
              Traitement de <span class="eb-mono">{{ selectedForDecision()!.reference }}</span>
            </h2>
            <span class="small eb-num" style="color: var(--eb-ink-secondary);">
              {{ selectedForDecision()!.clientId }} ·
              {{ selectedForDecision()!.amount | number:'1.2-2' }} DH ·
              {{ selectedForDecision()!.durationMonths }} mois ·
              {{ selectedForDecision()!.channel }}
            </span>
          </div>
          <div class="row g-3">
            <div class="col-md-3">
              <label class="form-label" for="decisionChoice">Décision</label>
              <select id="decisionChoice" class="form-select" [(ngModel)]="decisionChoice">
                <option value="ACCEPTEE">ACCEPTEE</option>
                <option value="REFUSEE">REFUSEE</option>
              </select>
            </div>
            <div class="col-md-9">
              <label class="form-label" for="decisionMotif">Motif (obligatoire)</label>
              <input id="decisionMotif" type="text" class="form-control" [(ngModel)]="decisionMotif"
                     placeholder="Ex. Capacité de remboursement vérifiée" />
            </div>
          </div>
          <div class="d-flex gap-2 mt-3">
            <button class="eb-btn-primary" [disabled]="savingDecision()" (click)="submitDecision()">
              @if (savingDecision()) {
                <span class="spinner-border spinner-border-sm me-2"></span>
              }
              Enregistrer la décision
            </button>
            <button class="eb-btn-secondary" (click)="selectedForDecision.set(null)">Annuler</button>
          </div>
        </section>
      }

      <!-- Table des demandes -->
      <section class="eb-surface overflow-hidden">
        <div class="table-responsive">
          <table class="eb-table">
            <thead>
              <tr>
                <th>Référence</th>
                <th>Client</th>
                <th>Canal</th>
                <th class="text-end">Montant</th>
                <th class="text-end">Durée</th>
                <th>Statut</th>
                <th>Motif</th>
                <th>Déposée le</th>
                <th class="text-end">Actions</th>
              </tr>
            </thead>
            <tbody>
              @for (c of credits(); track c.reference) {
                <tr>
                  <td class="eb-mono fw-medium">{{ c.reference }}</td>
                  <td>{{ c.clientId }}</td>
                  <td>
                    <span class="eb-channel">
                      <i class="bi" [class.bi-telegram]="c.channel === 'TELEGRAM'" [class.bi-window]="c.channel === 'ANGULAR'"></i>
                      {{ c.channel }}
                    </span>
                  </td>
                  <td class="text-end eb-num fw-medium">{{ c.amount | number:'1.2-2' }} DH</td>
                  <td class="text-end eb-num">{{ c.durationMonths }} mois</td>
                  <td>
                    @if (c.status === 'EN_ATTENTE') {
                      <span class="eb-status eb-status-pending">En attente</span>
                    } @else if (c.status === 'ACCEPTEE') {
                      <span class="eb-status eb-status-accepted">Acceptée</span>
                    } @else {
                      <span class="eb-status eb-status-refused">Refusée</span>
                    }
                  </td>
                  <td class="small" style="color: var(--eb-ink-secondary); max-width: 22ch;">{{ c.motif || '—' }}</td>
                  <td class="small eb-num" style="color: var(--eb-ink-secondary);">{{ c.createdAt | date:'dd/MM/yyyy HH:mm' }}</td>
                  <td class="text-end text-nowrap">
                    @if (c.status === 'EN_ATTENTE') {
                      <button class="eb-btn-primary py-1 px-2 me-1" (click)="openDecision(c, 'ACCEPTEE')">
                        Traiter
                      </button>
                    }
                    <button class="eb-btn-secondary py-1 px-2"
                            title="Rejouer le dernier événement Kafka (test d'idempotence)"
                            (click)="replayEvent(c)">
                      Rejouer
                    </button>
                  </td>
                </tr>
              } @empty {
                <tr>
                  <td colspan="9" class="text-center py-5" style="color: var(--eb-ink-muted);">
                    Aucune demande ne correspond aux filtres sélectionnés.
                  </td>
                </tr>
              }
            </tbody>
          </table>
        </div>
      </section>
    </div>
  `
})
export class AdvisorDashboard implements OnInit {
  private api = inject(CreditApiService);

  stats = signal<DashboardStats | null>(null);
  credits = signal<CreditRequest[]>([]);
  selectedForDecision = signal<CreditRequest | null>(null);
  savingDecision = signal(false);
  errorMsg = signal<string | null>(null);
  successMsg = signal<string | null>(null);

  fromDate = '';
  toDate = '';
  filterStatus: CreditStatus | '' = '';
  filterChannel: SubmissionChannel | '' = '';

  decisionChoice: 'ACCEPTEE' | 'REFUSEE' = 'ACCEPTEE';
  decisionMotif = '';

  ngOnInit(): void {
    this.refresh();
  }

  refresh(): void {
    this.errorMsg.set(null);
    this.api.getDashboard(this.fromDate || undefined, this.toDate || undefined).subscribe({
      next: s => this.stats.set(s),
      error: err => this.errorMsg.set(err?.error?.message ?? 'Erreur lors du chargement des indicateurs.')
    });
    this.api.getAllCredits({
      status: this.filterStatus,
      channel: this.filterChannel,
      from: this.fromDate || undefined,
      to: this.toDate || undefined
    }).subscribe({
      next: list => this.credits.set(list),
      error: err => this.errorMsg.set(err?.error?.message ?? 'Erreur lors du chargement des demandes.')
    });
  }

  resetFilters(): void {
    this.fromDate = '';
    this.toDate = '';
    this.filterStatus = '';
    this.filterChannel = '';
    this.refresh();
  }

  openDecision(c: CreditRequest, defaultChoice: 'ACCEPTEE' | 'REFUSEE'): void {
    this.selectedForDecision.set(c);
    this.decisionChoice = defaultChoice;
    this.decisionMotif = '';
    this.errorMsg.set(null);
    this.successMsg.set(null);
  }

  submitDecision(): void {
    const cr = this.selectedForDecision();
    if (!cr) return;
    if (!this.decisionMotif.trim()) {
      this.errorMsg.set('Le motif est obligatoire pour enregistrer une décision.');
      return;
    }
    this.savingDecision.set(true);
    this.api.decideCredit(cr.reference, this.decisionChoice, this.decisionMotif.trim()).subscribe({
      next: () => {
        this.successMsg.set(`Décision ${this.decisionChoice} enregistrée pour ${cr.reference}.`);
        this.selectedForDecision.set(null);
        this.savingDecision.set(false);
        this.refresh();
      },
      error: err => {
        this.errorMsg.set(err?.error?.message ?? 'Impossible d’enregistrer la décision.');
        this.savingDecision.set(false);
      }
    });
  }

  replayEvent(c: CreditRequest): void {
    this.api.replayLastEvent(c.reference).subscribe({
      next: evt => {
        this.successMsg.set(`Événement Kafka rejoué (${evt.eventId}) pour ${c.reference}.`);
      },
      error: err => this.errorMsg.set(err?.error?.message ?? 'Impossible de rejouer l’événement.')
    });
  }
}
