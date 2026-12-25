import { Component, OnInit, inject, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import { CreditApiService } from '../services/credit-api.service';
import { CreditNotification } from '../model/credit.model';

@Component({
  selector: 'app-notifications',
  standalone: true,
  imports: [DatePipe],
  template: `
    <div class="container">
      <div class="eb-page-header">
        <div>
          <h1 class="eb-page-title">Notifications</h1>
          <p class="eb-page-subtitle">Décisions reçues via Kafka avec déduplication stricte sur l'identifiant d'événement.</p>
        </div>
        <button class="eb-btn-secondary" (click)="loadNotifications()">
          <i class="bi bi-arrow-clockwise me-1"></i>Actualiser
        </button>
      </div>

      @if (errorMsg()) {
        <div class="eb-notice eb-notice-error mb-4">{{ errorMsg() }}</div>
      }

      <section class="eb-surface overflow-hidden">
        @for (n of notifications(); track n.id) {
          <div class="p-3 p-md-4 border-bottom d-flex justify-content-between align-items-start gap-3"
               [style.background]="n.readFlag ? 'var(--eb-surface)' : '#fafbf9'">
            <div style="min-width: 0;">
              <div class="d-flex align-items-center flex-wrap gap-2 mb-2">
                <span class="eb-mono small fw-semibold">{{ n.reference }}</span>
                @if (n.status === 'ACCEPTEE') {
                  <span class="eb-status eb-status-accepted">Acceptée</span>
                } @else {
                  <span class="eb-status eb-status-refused">Refusée</span>
                }
                <span class="eb-channel">{{ n.channel }}</span>
                @if (!n.readFlag) {
                  <span class="small fw-semibold" style="color: var(--eb-accent);">Non lu</span>
                }
              </div>
              <p class="mb-1" style="font-size: 0.9375rem; color: var(--eb-ink);">{{ n.message }}</p>
              <div class="small eb-num" style="color: var(--eb-ink-muted);">
                {{ n.createdAt | date:'dd/MM/yyyy HH:mm:ss' }}
                &nbsp;·&nbsp;
                <span class="eb-mono">{{ n.eventId }}</span>
              </div>
            </div>
            @if (!n.readFlag) {
              <button class="eb-btn-secondary py-1 px-3 text-nowrap" (click)="markRead(n)">
                Marquer lu
              </button>
            }
          </div>
        } @empty {
          <div class="text-center py-5" style="color: var(--eb-ink-muted);">
            Aucune notification enregistrée pour le moment.
          </div>
        }
      </section>
    </div>
  `
})
export class Notifications implements OnInit {
  private api = inject(CreditApiService);

  notifications = signal<CreditNotification[]>([]);
  errorMsg = signal<string | null>(null);

  ngOnInit(): void {
    this.loadNotifications();
  }

  loadNotifications(): void {
    this.errorMsg.set(null);
    this.api.getMyNotifications().subscribe({
      next: data => this.notifications.set(data),
      error: err => this.errorMsg.set(err?.error?.message ?? 'Erreur lors du chargement des notifications.')
    });
  }

  markRead(n: CreditNotification): void {
    this.api.markNotificationRead(n.id).subscribe({
      next: () => this.loadNotifications(),
      error: err => this.errorMsg.set(err?.error?.message ?? 'Action impossible.')
    });
  }
}
