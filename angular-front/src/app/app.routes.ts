import { Routes } from '@angular/router';
import { Accounts } from './accounts/accounts';
import { BotUi } from './boot-ui/boot-ui';
import { Home } from './home/home';
import { Credits } from './credits/credits';
import { TelegramLink } from './telegram-link/telegram-link';
import { Notifications } from './notifications/notifications';
import { AdvisorDashboard } from './advisor-dashboard/advisor-dashboard';
import { AuditJournal } from './audit-journal/audit-journal';
import { authGuard, roleGuard } from './guards/auth.guard';

export const routes: Routes = [
  { path: '', component: Home },
  { path: 'credits', component: Credits, canActivate: [roleGuard('CLIENT')] },
  { path: 'telegram-link', component: TelegramLink, canActivate: [roleGuard('CLIENT')] },
  { path: 'notifications', component: Notifications, canActivate: [roleGuard('CLIENT')] },
  { path: 'advisor', component: AdvisorDashboard, canActivate: [roleGuard('CONSEILLER')] },
  { path: 'audit', component: AuditJournal, canActivate: [roleGuard('CONSEILLER')] },
  { path: 'accounts', component: Accounts, canActivate: [authGuard] },
  { path: 'bot', component: BotUi, canActivate: [authGuard] },
  { path: '**', redirectTo: '' }
];
