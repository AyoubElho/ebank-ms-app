import { Injectable, computed, signal } from '@angular/core';
import Keycloak from 'keycloak-js';
import { environment } from '../../environments/environment';

@Injectable({
  providedIn: 'root'
})
export class AuthService {
  private keycloak: Keycloak;

  readonly initialized = signal(false);
  readonly authenticated = signal(false);
  readonly username = signal<string>('');
  readonly email = signal<string>('');
  readonly fullName = signal<string>('');
  readonly roles = signal<string[]>([]);
  readonly initError = signal<string | null>(null);

  readonly isClient = computed(() => this.roles().includes('CLIENT'));
  readonly isConseiller = computed(() => this.roles().includes('CONSEILLER'));

  constructor() {
    this.keycloak = new Keycloak({
      url: environment.keycloak.url,
      realm: environment.keycloak.realm,
      clientId: environment.keycloak.clientId
    });
  }

  async init(): Promise<void> {
    try {
      const auth = await this.keycloak.init({
        onLoad: 'check-sso',
        pkceMethod: 'S256',
        checkLoginIframe: false
      });
      this.authenticated.set(auth);
      if (auth) {
        this.syncProfile();
      }
      this.initError.set(null);
    } catch (err) {
      console.warn('Keycloak init failed (Keycloak may still be starting):', err);
      this.authenticated.set(false);
      this.initError.set('Impossible de contacter le serveur Keycloak (http://localhost:8080).');
    } finally {
      this.initialized.set(true);
    }
  }

  private syncProfile(): void {
    const tokenParsed = this.keycloak.tokenParsed as Record<string, any> | undefined;
    if (!tokenParsed) return;
    this.username.set(tokenParsed['preferred_username'] ?? '');
    this.email.set(tokenParsed['email'] ?? '');
    const first = tokenParsed['given_name'] ?? '';
    const last = tokenParsed['family_name'] ?? '';
    this.fullName.set(`${first} ${last}`.trim() || this.username());

    const realmRoles: string[] = tokenParsed['realm_access']?.['roles'] ?? [];
    this.roles.set(realmRoles.map(r => r.toUpperCase()));
  }

  login(redirectUri?: string): Promise<void> {
    return this.keycloak.login({
      redirectUri: redirectUri ?? window.location.origin + '/'
    });
  }

  logout(): Promise<void> {
    return this.keycloak.logout({
      redirectUri: window.location.origin + '/'
    });
  }

  async getValidToken(): Promise<string | null> {
    if (!this.keycloak.authenticated) {
      return null;
    }
    try {
      await this.keycloak.updateToken(30);
      this.syncProfile();
      return this.keycloak.token ?? null;
    } catch {
      this.authenticated.set(false);
      return null;
    }
  }

  hasRole(role: string): boolean {
    return this.roles().includes(role.toUpperCase());
  }
}
