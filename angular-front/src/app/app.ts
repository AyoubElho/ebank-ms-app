import { Component, effect, inject, signal } from '@angular/core';
import { RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { AuthService } from './services/auth.service';
import { CreditApiService } from './services/credit-api.service';

@Component({
  imports: [RouterOutlet, RouterLink, RouterLinkActive],
  selector: 'app-root',
  styleUrl: './app.css',
  templateUrl: './app.html',
})
export class App {
  protected readonly title = signal('E-Bank Crédit');
  public auth = inject(AuthService);
  public creditApi = inject(CreditApiService);

  constructor() {
    effect(() => {
      if (this.auth.authenticated() && this.auth.isClient()) {
        this.creditApi.refreshUnreadCount();
      }
    });
  }
}
