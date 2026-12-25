import { Component, OnInit, inject, signal } from '@angular/core';
import { DatePipe, DecimalPipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { CreditApiService } from '../services/credit-api.service';
import { CreditRequest } from '../model/credit.model';

@Component({
  selector: 'app-credits',
  standalone: true,
  imports: [FormsModule, DecimalPipe, DatePipe],
  template: `
    <div class="container">
      <div class="eb-page-header">
        <div>
          <h1 class="eb-page-title">Mes demandes de crédit</h1>
          <p class="eb-page-subtitle">Déposez une demande depuis Angular ou suivez celles enregistrées via Telegram.</p>
        </div>
        <button class="eb-btn-secondary" (click)="loadCredits()">
          <i class="bi bi-arrow-clockwise me-1"></i>Actualiser
        </button>
      </div>

      @if (errorMsg()) {
        <div class="eb-notice eb-notice-error mb-4">
          <span>{{ errorMsg() }}</span>
          <button type="button" class="btn-close btn-sm" (click)="errorMsg.set(null)" aria-label="Fermer"></button>
        </div>
      }

      @if (lastCreated()) {
        <div class="eb-notice eb-notice-success mb-4">
          <span>
            Demande enregistrée. Référence :
            <strong class="eb-mono ms-1">{{ lastCreated()!.reference }}</strong>
            — statut <strong>En attente</strong>.
          </span>
          <button type="button" class="btn-close btn-sm" (click)="lastCreated.set(null)" aria-label="Fermer"></button>
        </div>
      }

      <!-- Formulaire de dépôt -->
      <section class="eb-surface p-4 mb-4">
        <div class="d-flex justify-content-between align-items-baseline mb-3">
          <h2 class="eb-section-title">Déposer une nouvelle demande</h2>
          <span class="small" style="color: var(--eb-ink-muted);">Canal : Angular</span>
        </div>

        @if (!confirming()) {
          <form class="row g-3 align-items-end" (ngSubmit)="openConfirmation()">
            <div class="col-md-5">
              <label class="form-label" for="creditAmount">Montant (DH)</label>
              <input id="creditAmount" type="number" class="form-control eb-num" name="amount"
                     [(ngModel)]="amount" min="1000" max="10000000" step="500" required />
            </div>
            <div class="col-md-4">
              <label class="form-label" for="creditDuration">Durée (mois)</label>
              <input id="creditDuration" type="number" class="form-control eb-num" name="durationMonths"
                     [(ngModel)]="durationMonths" min="1" max="360" required />
            </div>
            <div class="col-md-3">
              <button type="submit" class="eb-btn-primary w-100">Vérifier et continuer</button>
            </div>
          </form>
        } @else {
          <div class="eb-surface-muted p-3 p-md-4">
            <div class="fw-semibold mb-2">Confirmation du dépôt</div>
            <p class="small mb-3" style="color: var(--eb-ink-secondary);">
              Montant demandé : <strong class="eb-num" style="color: var(--eb-ink);">{{ amount | number:'1.2-2' }} DH</strong>
              &nbsp;·&nbsp;
              Durée : <strong class="eb-num" style="color: var(--eb-ink);">{{ durationMonths }} mois</strong>
              &nbsp;·&nbsp;
              Canal : <strong style="color: var(--eb-ink);">ANGULAR</strong>
            </p>
            <div class="d-flex flex-wrap gap-2">
              <button class="eb-btn-primary" [disabled]="submitting()" (click)="confirmSubmit()">
                @if (submitting()) {
                  <span class="spinner-border spinner-border-sm me-2"></span>
                }
                Confirmer le dépôt
              </button>
              <button class="eb-btn-secondary" [disabled]="submitting()" (click)="confirming.set(false)">
                Modifier
              </button>
            </div>
          </div>
        }
      </section>

      <!-- Tableau de suivi -->
      <section class="eb-surface overflow-hidden">
        <div class="px-3 py-2 border-bottom d-flex justify-content-between align-items-center" style="background: var(--eb-surface-muted);">
          <span class="small fw-semibold" style="color: var(--eb-ink-secondary);">Historique de mes demandes</span>
          <span class="small eb-num" style="color: var(--eb-ink-muted);">{{ credits().length }} dossier(s)</span>
        </div>
        <div class="table-responsive">
          <table class="eb-table">
            <thead>
              <tr>
                <th>Référence</th>
                <th>Canal</th>
                <th class="text-end">Montant</th>
                <th class="text-end">Durée</th>
                <th>Statut</th>
                <th>Motif</th>
                <th>Déposée le</th>
                <th>Traitée le</th>
              </tr>
            </thead>
            <tbody>
              @for (c of credits(); track c.reference) {
                <tr>
                  <td class="eb-mono fw-medium">{{ c.reference }}</td>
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
                  <td class="small" style="color: var(--eb-ink-secondary); max-width: 24ch;">{{ c.motif || '—' }}</td>
                  <td class="small eb-num" style="color: var(--eb-ink-secondary);">{{ c.createdAt | date:'dd/MM/yyyy HH:mm' }}</td>
                  <td class="small eb-num" style="color: var(--eb-ink-secondary);">{{ c.decidedAt ? (c.decidedAt | date:'dd/MM/yyyy HH:mm') : '—' }}</td>
                </tr>
              } @empty {
                <tr>
                  <td colspan="8" class="text-center py-5" style="color: var(--eb-ink-muted);">
                    Aucune demande enregistrée pour le moment.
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
export class Credits implements OnInit {
  private api = inject(CreditApiService);

  amount = 50000;
  durationMonths = 24;

  credits = signal<CreditRequest[]>([]);
  confirming = signal(false);
  submitting = signal(false);
  errorMsg = signal<string | null>(null);
  lastCreated = signal<CreditRequest | null>(null);

  ngOnInit(): void {
    this.loadCredits();
  }

  loadCredits(): void {
    this.api.getMyCredits().subscribe({
      next: data => this.credits.set(data),
      error: err => this.errorMsg.set(err?.error?.message ?? 'Erreur lors du chargement de vos demandes.')
    });
  }

  openConfirmation(): void {
    this.errorMsg.set(null);
    if (!this.amount || this.amount < 1000 || this.amount > 10000000) {
      this.errorMsg.set('Le montant doit être compris entre 1 000 DH et 10 000 000 DH.');
      return;
    }
    if (!this.durationMonths || this.durationMonths < 1 || this.durationMonths > 360) {
      this.errorMsg.set('La durée doit être comprise entre 1 et 360 mois.');
      return;
    }
    this.confirming.set(true);
  }

  confirmSubmit(): void {
    this.submitting.set(true);
    this.errorMsg.set(null);
    this.api.submitCredit(this.amount, this.durationMonths).subscribe({
      next: created => {
        this.lastCreated.set(created);
        this.confirming.set(false);
        this.submitting.set(false);
        this.loadCredits();
      },
      error: err => {
        this.errorMsg.set(err?.error?.message ?? 'Échec de l’enregistrement de la demande.');
        this.submitting.set(false);
      }
    });
  }
}
