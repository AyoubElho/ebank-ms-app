import { Injectable, inject, signal } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable, tap } from 'rxjs';
import { environment } from '../../environments/environment';
import {
  AuditEntry,
  CreditNotification,
  CreditRequest,
  CreditStatus,
  DashboardStats,
  SubmissionChannel,
  TelegramLinkStatus
} from '../model/credit.model';

@Injectable({
  providedIn: 'root'
})
export class CreditApiService {
  private http = inject(HttpClient);
  private creditBase = `${environment.apiUrl}/CREDIT-SERVICE`;
  private notifBase = `${environment.apiUrl}/NOTIFICATION-SERVICE`;
  private auditBase = `${environment.apiUrl}/AUDIT-SERVICE`;

  readonly unreadNotifications = signal<number>(0);

  // --- Client credit endpoints ---
  submitCredit(amount: number, durationMonths: number): Observable<CreditRequest> {
    return this.http.post<CreditRequest>(`${this.creditBase}/api/credits`, {
      amount,
      durationMonths
    });
  }

  getMyCredits(): Observable<CreditRequest[]> {
    return this.http.get<CreditRequest[]>(`${this.creditBase}/api/credits/my`);
  }

  getCreditByReference(reference: string): Observable<CreditRequest> {
    return this.http.get<CreditRequest>(`${this.creditBase}/api/credits/${encodeURIComponent(reference)}`);
  }

  // --- Telegram pairing endpoints ---
  getTelegramStatus(): Observable<TelegramLinkStatus> {
    return this.http.get<TelegramLinkStatus>(`${this.creditBase}/api/telegram-link/status`);
  }

  generateTelegramCode(): Observable<TelegramLinkStatus> {
    return this.http.post<TelegramLinkStatus>(`${this.creditBase}/api/telegram-link/code`, {});
  }

  unlinkTelegram(): Observable<void> {
    return this.http.delete<void>(`${this.creditBase}/api/telegram-link`);
  }

  // --- Advisor endpoints ---
  getAllCredits(filters?: {
    status?: CreditStatus | '';
    channel?: SubmissionChannel | '';
    from?: string;
    to?: string;
  }): Observable<CreditRequest[]> {
    let params = new HttpParams();
    if (filters?.status) params = params.set('status', filters.status);
    if (filters?.channel) params = params.set('channel', filters.channel);
    if (filters?.from) params = params.set('from', filters.from);
    if (filters?.to) params = params.set('to', filters.to);
    return this.http.get<CreditRequest[]>(`${this.creditBase}/api/credits`, { params });
  }

  getDashboard(from?: string, to?: string): Observable<DashboardStats> {
    let params = new HttpParams();
    if (from) params = params.set('from', from);
    if (to) params = params.set('to', to);
    return this.http.get<DashboardStats>(`${this.creditBase}/api/credits/dashboard`, { params });
  }

  decideCredit(reference: string, decision: 'ACCEPTEE' | 'REFUSEE', motif: string): Observable<CreditRequest> {
    return this.http.post<CreditRequest>(
      `${this.creditBase}/api/credits/${encodeURIComponent(reference)}/decision`,
      { decision, motif }
    );
  }

  replayLastEvent(reference: string): Observable<any> {
    return this.http.post(
      `${this.creditBase}/api/credits/${encodeURIComponent(reference)}/replay-event`,
      {}
    );
  }

  // --- Notification endpoints ---
  getMyNotifications(): Observable<CreditNotification[]> {
    return this.http.get<CreditNotification[]>(`${this.notifBase}/api/notifications/my`).pipe(
      tap(list => this.unreadNotifications.set(list.filter(n => !n.readFlag).length))
    );
  }

  refreshUnreadCount(): void {
    this.http.get<{ count: number }>(`${this.notifBase}/api/notifications/my/unread-count`)
      .subscribe({
        next: res => this.unreadNotifications.set(res.count),
        error: () => {}
      });
  }

  markNotificationRead(id: number): Observable<CreditNotification> {
    return this.http.post<CreditNotification>(`${this.notifBase}/api/notifications/${id}/read`, {});
  }

  // --- Audit Journal endpoints (Extension) ---
  getAuditLogs(reference?: string): Observable<AuditEntry[]> {
    let params = new HttpParams();
    if (reference?.trim()) params = params.set('reference', reference.trim());
    return this.http.get<AuditEntry[]>(`${this.auditBase}/api/audit`, { params });
  }
}
