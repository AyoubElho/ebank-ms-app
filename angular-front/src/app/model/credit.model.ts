export type CreditStatus = 'EN_ATTENTE' | 'ACCEPTEE' | 'REFUSEE';
export type SubmissionChannel = 'ANGULAR' | 'TELEGRAM';

export interface CreditRequest {
  id: number;
  reference: string;
  clientId: string;
  clientEmail?: string;
  amount: number;
  durationMonths: number;
  channel: SubmissionChannel;
  status: CreditStatus;
  motif?: string;
  advisorId?: string;
  createdAt: string;
  decidedAt?: string;
  lastEventId?: string;
  lastEventType?: string;
}

export interface DashboardStats {
  totalCount: number;
  pendingCount: number;
  acceptedCount: number;
  refusedCount: number;
  angularCount: number;
  telegramCount: number;
  averageDecisionDelayMinutes: number | null;
  averageDecisionDelayFormatted: string;
  fromDate: string | null;
  toDate: string | null;
}

export interface TelegramLinkStatus {
  clientId: string;
  linked: boolean;
  telegramChatId?: number | null;
  linkCode?: string | null;
  linkCodeExpiresAt?: string | null;
  linkedAt?: string | null;
}

export interface CreditNotification {
  id: number;
  eventId: string;
  reference: string;
  clientId: string;
  status: string;
  channel: string;
  amount: number;
  durationMonths: number;
  motif?: string;
  message: string;
  readFlag: boolean;
  occurredAt: string;
  createdAt: string;
}

export interface AuditEntry {
  id: number;
  eventId: string;
  eventType: string;
  reference: string;
  clientId: string;
  advisorId?: string;
  amount: number;
  durationMonths: number;
  channel: string;
  status: string;
  motif?: string;
  kafkaPartition?: number;
  kafkaOffset?: number;
  occurredAt: string;
  recordedAt: string;
}
