import { Component, OnInit, inject, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import { CreditApiService } from '../services/credit-api.service';
import { TelegramLinkStatus } from '../model/credit.model';

@Component({
  selector: 'app-telegram-link',
  standalone: true,
  imports: [DatePipe],
  template: `
    <div class="container">
      <div class="eb-page-header">
        <div>
          <h1 class="eb-page-title">Association Telegram</h1>
          <p class="eb-page-subtitle">Reliez votre compte Telegram à votre identité E-Bank vérifiée pour utiliser le bot MCP.</p>
        </div>
        <button class="eb-btn-secondary" (click)="loadStatus()">
          <i class="bi bi-arrow-clockwise me-1"></i>Actualiser
        </button>
      </div>

      @if (errorMsg()) {
        <div class="eb-notice eb-notice-error mb-4">{{ errorMsg() }}</div>
      }
      @if (copied()) {
        <div class="eb-notice eb-notice-success mb-4">
          <span>Commande copiée dans le presse-papiers.</span>
        </div>
      }

      <div class="row g-4">
        <div class="col-lg-7">
          <section class="eb-surface p-4">
            <div class="d-flex justify-content-between align-items-center mb-3">
              <h2 class="eb-section-title">État de la liaison</h2>
              @if (status()?.linked) {
                <span class="eb-status eb-status-accepted">Associé</span>
              } @else {
                <span class="eb-status eb-status-pending">Non associé</span>
              }
            </div>

            @if (status()?.linked) {
              <dl class="row small mb-4">
                <dt class="col-sm-4" style="color: var(--eb-ink-muted);">Compte E-Bank</dt>
                <dd class="col-sm-8 eb-mono mb-2">{{ status()!.clientId }}</dd>
                <dt class="col-sm-4" style="color: var(--eb-ink-muted);">Chat ID Telegram</dt>
                <dd class="col-sm-8 eb-mono mb-2">{{ status()!.telegramChatId }}</dd>
                <dt class="col-sm-4" style="color: var(--eb-ink-muted);">Date d'association</dt>
                <dd class="col-sm-8 eb-num mb-0">{{ status()!.linkedAt | date:'dd/MM/yyyy HH:mm' }}</dd>
              </dl>
            } @else {
              <p class="small mb-4" style="color: var(--eb-ink-secondary);">
                Aucun compte Telegram n'est actuellement relié à votre session. Générez un code temporaire puis envoyez-le au bot.
              </p>
            }

            <div class="d-flex flex-wrap gap-2">
              <button class="eb-btn-primary" (click)="generateCode()">
                Générer un code d'association
              </button>
              @if (status()?.linked) {
                <button class="eb-btn-danger-outline" (click)="unlink()">
                  Dissocier
                </button>
              }
            </div>

            @if (status()?.linkCode) {
              <hr class="my-4" style="border-color: var(--eb-border);" />
              <div class="small mb-2" style="color: var(--eb-ink-secondary);">
                Envoyez cette commande exacte au bot Telegram :
              </div>
              <div class="eb-surface-muted p-3 d-flex align-items-center justify-content-between gap-3">
                <code class="eb-mono fs-5 fw-semibold" style="color: var(--eb-ink);">/link {{ status()!.linkCode }}</code>
                <button class="eb-btn-secondary py-1 px-3" (click)="copyCommand()">Copier</button>
              </div>
              <div class="small eb-num mt-2" style="color: var(--eb-ink-muted);">
                Expire le {{ status()!.linkCodeExpiresAt | date:'dd/MM/yyyy HH:mm:ss' }}
              </div>
            }
          </section>
        </div>

        <div class="col-lg-5">
          <aside class="eb-surface p-4">
            <h2 class="eb-section-title mb-3">Procédure</h2>
            <ol class="small mb-0 ps-3" style="color: var(--eb-ink-secondary); line-height: 1.7;">
              <li class="mb-2">Générez un code temporaire valable 15 minutes depuis cette session authentifiée.</li>
              <li class="mb-2">Ouvrez votre conversation avec le bot Telegram E-Bank et envoyez la commande <span class="eb-mono">/link EBK-XXXXXX</span>.</li>
              <li class="mb-2">Indiquez le montant et la durée souhaités pour votre demande de crédit.</li>
              <li>Relisez le récapitulatif et répondez explicitement <strong>OUI</strong> pour enregistrer la demande.</li>
            </ol>
          </aside>
        </div>
      </div>
    </div>
  `
})
export class TelegramLink implements OnInit {
  private api = inject(CreditApiService);

  status = signal<TelegramLinkStatus | null>(null);
  errorMsg = signal<string | null>(null);
  copied = signal(false);

  ngOnInit(): void {
    this.loadStatus();
  }

  loadStatus(): void {
    this.errorMsg.set(null);
    this.api.getTelegramStatus().subscribe({
      next: s => this.status.set(s),
      error: err => this.errorMsg.set(err?.error?.message ?? 'Impossible de charger le statut Telegram.')
    });
  }

  generateCode(): void {
    this.errorMsg.set(null);
    this.copied.set(false);
    this.api.generateTelegramCode().subscribe({
      next: s => this.status.set(s),
      error: err => this.errorMsg.set(err?.error?.message ?? 'Impossible de générer le code.')
    });
  }

  unlink(): void {
    this.api.unlinkTelegram().subscribe({
      next: () => this.loadStatus(),
      error: err => this.errorMsg.set(err?.error?.message ?? 'Impossible de dissocier le compte.')
    });
  }

  copyCommand(): void {
    const code = this.status()?.linkCode;
    if (!code) return;
    navigator.clipboard.writeText(`/link ${code}`).then(() => {
      this.copied.set(true);
      setTimeout(() => this.copied.set(false), 3000);
    });
  }
}
