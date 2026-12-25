import { Component, OnInit, inject, signal } from '@angular/core';
import { DatePipe, DecimalPipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { CreditApiService } from '../services/credit-api.service';
import { AuditEntry } from '../model/credit.model';

@Component({
  selector: 'app-audit-journal',
  standalone: true,
  imports: [FormsModule, DatePipe, DecimalPipe],
  template: `
    <div class="container">
      <div class="eb-page-header">
        <div>
          <h1 class="eb-page-title">Journal d'audit</h1>
          <p class="eb-page-subtitle">
            Historique immuable des événements Kafka consommés par <span class="eb-mono">audit-group</span>.
          </p>
        </div>
        <button class="eb-btn-secondary" (click)="loadLogs()">
          <i class="bi bi-arrow-clockwise me-1"></i>Actualiser
        </button>
      </div>

      @if (errorMsg()) {
        <div class="eb-notice eb-notice-error mb-4">{{ errorMsg() }}</div>
      }

      <section class="eb-surface p-3 mb-4">
        <form class="row g-2 align-items-center" (ngSubmit)="loadLogs()">
          <div class="col-md-8">
            <input type="text" class="form-control eb-mono" name="searchRef" [(ngModel)]="searchReference"
                   placeholder="Filtrer par référence (ex. CR-2026-123456)" />
          </div>
          <div class="col-md-4 d-flex gap-2">
            <button type="submit" class="eb-btn-primary flex-fill">Rechercher</button>
            <button type="button" class="eb-btn-secondary" (click)="clearSearch()">Tout</button>
          </div>
        </form>
      </section>

      <section class="eb-surface overflow-hidden">
        <div class="table-responsive">
          <table class="eb-table" style="font-size: 0.8125rem;">
            <thead>
              <tr>
                <th>Événement</th>
                <th>Référence</th>
                <th>Client</th>
                <th>Conseiller</th>
                <th>Canal</th>
                <th class="text-end">Montant</th>
                <th>Statut</th>
                <th>Motif</th>
                <th>Partition / Offset</th>
                <th>Event ID</th>
                <th>Horodatage</th>
              </tr>
            </thead>
            <tbody>
              @for (e of entries(); track e.eventId) {
                <tr>
                  <td>
                    @if (e.eventType === 'CREDIT_CREATED') {
                      <span class="eb-status eb-status-pending">CREATED</span>
                    } @else {
                      <span class="eb-status eb-status-accepted">DECIDED</span>
                    }
                  </td>
                  <td class="eb-mono fw-medium">{{ e.reference }}</td>
                  <td>{{ e.clientId }}</td>
                  <td style="color: var(--eb-ink-secondary);">{{ e.advisorId || '—' }}</td>
                  <td>{{ e.channel }}</td>
                  <td class="text-end eb-num">{{ e.amount | number:'1.0-0' }} DH</td>
                  <td>{{ e.status }}</td>
                  <td style="color: var(--eb-ink-secondary); max-width: 20ch;">{{ e.motif || '—' }}</td>
                  <td class="eb-mono" style="color: var(--eb-ink-secondary);">p{{ e.kafkaPartition }}:{{ e.kafkaOffset }}</td>
                  <td class="eb-mono" style="color: var(--eb-ink-muted);" [title]="e.eventId">{{ e.eventId.slice(0, 8) }}</td>
                  <td class="eb-num" style="color: var(--eb-ink-secondary);">{{ e.occurredAt | date:'dd/MM/yyyy HH:mm:ss' }}</td>
                </tr>
              } @empty {
                <tr>
                  <td colspan="11" class="text-center py-5" style="color: var(--eb-ink-muted);">
                    Aucune entrée d'audit trouvée.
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
export class AuditJournal implements OnInit {
  private api = inject(CreditApiService);

  entries = signal<AuditEntry[]>([]);
  searchReference = '';
  errorMsg = signal<string | null>(null);

  ngOnInit(): void {
    this.loadLogs();
  }

  loadLogs(): void {
    this.errorMsg.set(null);
    this.api.getAuditLogs(this.searchReference).subscribe({
      next: data => this.entries.set(data),
      error: err => this.errorMsg.set(err?.error?.message ?? 'Erreur lors du chargement du journal d’audit.')
    });
  }

  clearSearch(): void {
    this.searchReference = '';
    this.loadLogs();
  }
}
