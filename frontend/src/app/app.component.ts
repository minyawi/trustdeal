import { Component, OnInit, signal } from '@angular/core';
import { Router, RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { FormsModule } from '@angular/forms';
import { SupabaseService } from './supabase.service';

@Component({
  selector: 'app-root',
  standalone: true,
  imports: [RouterOutlet, RouterLink, RouterLinkActive, FormsModule],
  template: `
    <header class="site-header">
      <div class="container header-inner">
        <a class="brand" routerLink="/">
          <span class="brand-mark">T</span>
          <span>
            TrustDeal
            <small>Bons plans vérifiés</small>
          </span>
        </a>

        <nav class="nav">
          <a routerLink="/" [routerLinkActiveOptions]="{ exact: true }" routerLinkActive="active">Bons plans</a>
          <a routerLink="/agent" routerLinkActive="active">Agent IA</a>
          <a routerLink="/merchants" routerLinkActive="active">Confiance vendeurs</a>
          <a routerLink="/interests" routerLinkActive="active">Mes intérêts</a>
        </nav>

        <div class="auth-box" style="position:relative;">
          @if (userEmail()) {
            <button class="btn btn-ghost" type="button" (click)="menuOpen.set(!menuOpen())" style="display:flex;align-items:center;gap:10px; padding:6px 10px; border:1px solid rgba(255,255,255,.18); background:rgba(255,255,255,.06); border-radius:999px;">
              <span style="width:32px;height:32px;border-radius:50%;background:linear-gradient(135deg,#3b82f6,#8b5cf6);color:#fff;display:inline-flex;align-items:center;justify-content:center;font-weight:700;font-size:13px; flex:0 0 32px;">{{ displayName().charAt(0).toUpperCase() }}</span>
              <span style="max-width:140px; overflow:hidden; text-overflow:ellipsis; white-space:nowrap; color:#ffffff; font-weight:600; font-size:14px;">{{ displayName() }}</span>
              <span style="color:rgba(255,255,255,.8); font-size:12px;">▾</span>
            </button>
            @if (menuOpen()) {
              <div style="position:absolute; right:0; top:52px; background:#ffffff; border:1px solid #e5e7eb; border-radius:16px; box-shadow:0 16px 40px rgba(15,23,42,.14); min-width:280px; z-index:30; overflow:hidden;">
                <div style="padding:16px; background:linear-gradient(135deg,#f8fbff,#f5f3ff); border-bottom:1px solid #eef2f7; display:flex; gap:12px; align-items:center;">
                  <div style="width:46px;height:46px;border-radius:50%;background:linear-gradient(135deg,#3b82f6,#8b5cf6);color:#fff;display:flex;align-items:center;justify-content:center;font-weight:800; flex:0 0 46px;">{{ displayName().charAt(0).toUpperCase() }}</div>
                  <div style="min-width:0;">
                    <div style="font-weight:700; color:#111827; font-size:15px;">{{ displayName() }}</div>
                    <div style="font-size:12px; color:#6b7280; overflow:hidden; text-overflow:ellipsis; white-space:nowrap;">{{ userEmail() }}</div>
                    <div style="margin-top:6px;"><span style="font-size:11px; background:#eaf2ff; color:#2563eb; padding:3px 8px; border-radius:999px; font-weight:600;">Membre TrustDeal</span></div>
                  </div>
                </div>
                <div style="padding:6px;">
                  <button type="button" (click)="openSubmitDeal()" style="display:flex; width:100%; align-items:center; gap:10px; padding:11px 12px; background:transparent; border:0; cursor:pointer; color:#111827; border-radius:10px; font-size:14px; font-weight:500; text-align:left;">
                    <span style="width:28px; text-align:center;">➕</span><span>Poster un deal</span>
                  </button>
                  <button type="button" (click)="toggleAlertsFromMenu()" style="display:flex; width:100%; align-items:center; gap:10px; padding:11px 12px; background:transparent; border:0; cursor:pointer; color:#111827; border-radius:10px; font-size:14px; font-weight:500; text-align:left;">
                    <span style="width:28px; text-align:center;">🔔</span><span>{{ alertsLabel() }}</span>
                  </button>
                  <button type="button" (click)="logout(); menuOpen.set(false)" style="display:flex; width:100%; align-items:center; gap:10px; padding:11px 12px; background:transparent; border:0; cursor:pointer; color:#374151; border-radius:10px; font-size:14px; font-weight:500; text-align:left;">
                    <span style="width:28px; text-align:center;">↩</span><span>Se déconnecter</span>
                  </button>
                </div>
              </div>
            }
          } @else {
            <button class="btn btn-ghost" type="button" (click)="showLogin.set(!showLogin())">
              Connexion
            </button>
          }
        </div>
      </div>

      @if (showLogin() && !userEmail()) {
        <div class="container auth-panel">
          <input class="input" type="email" [(ngModel)]="email" placeholder="email" />
          <input class="input" type="password" [(ngModel)]="password" placeholder="mot de passe" />
          <button class="btn btn-primary" type="button" (click)="login()">Se connecter</button>
          <button class="btn" type="button" (click)="signup()">Créer un compte</button>
          @if (authMessage()) {
            <span class="auth-msg">{{ authMessage() }}</span>
          }
        </div>
      }
    </header>

    <main>
      <router-outlet />
    </main>

    <footer class="site-footer">
      <div class="container footer-inner">
        <span>TrustDeal — Les bons plans, sans les pièges. Les scores de confiance sont explicables, jamais des garanties.</span>
      </div>
    </footer>
  `,
  styles: [`
    .auth-box { display:flex; align-items:center; gap:8px; margin-left:auto; }
    .auth-user { font-size: 0.85rem; opacity: 0.85; max-width: 220px; overflow:hidden; text-overflow:ellipsis; white-space:nowrap; }
    .auth-panel { display:flex; gap:8px; align-items:center; padding: 0 0 12px 0; flex-wrap:wrap; }
    .auth-panel .input { max-width: 220px; }
    .auth-msg { font-size: 0.85rem; opacity: 0.9; }
  `]
})
export class AppComponent implements OnInit {
  email = '';
  password = '';
  readonly userEmail = signal<string | null>(null);
  readonly showLogin = signal(false);
  readonly authMessage = signal<string | null>(null);
  readonly menuOpen = signal(false);

  displayName(): string {
    const email = this.userEmail();
    if (!email) return 'Utilisateur';
    const name = email.split('@')[0] || 'Utilisateur';
    return name.length > 24 ? name.slice(0, 24) : name;
  }

  async openSubmitDeal() {
    this.menuOpen.set(false);
    await this.router.navigate(['/'], { queryParams: { submit: '1' } });
    window.dispatchEvent(new CustomEvent('open-submit-deal'));
  }

  alertsLabel(): string {
    return localStorage.getItem('trustdeal_alerts') === '1' ? 'Désactiver les alertes' : 'Activer les alertes';
  }

  toggleAlertsFromMenu() {
    this.menuOpen.set(false);
    window.dispatchEvent(new CustomEvent('toggle-alerts'));
  }

  constructor(private readonly supabase: SupabaseService, private readonly router: Router) {}

  async ngOnInit() {
    const session = await this.supabase.getSession();
    const email = session?.user?.email ?? null;
    this.userEmail.set(email);
    if (email) localStorage.setItem('trustdeal_user', email); else localStorage.removeItem('trustdeal_user');
    this.supabase.onAuthChange((s) => {
      const e = s?.user?.email ?? null;
      this.userEmail.set(e);
      if (e) localStorage.setItem('trustdeal_user', e); else localStorage.removeItem('trustdeal_user');
    });
  }

  async login() {
    this.authMessage.set(null);
    const { error } = await this.supabase.signInWithEmail(this.email, this.password);
    this.authMessage.set(error ? error.message : 'Connecté.');
    if (!error) this.showLogin.set(false);
  }

  async signup() {
    this.authMessage.set(null);
    const { error } = await this.supabase.signUpWithEmail(this.email, this.password);
    this.authMessage.set(error ? error.message : 'Compte créé. Vérifie ton email si la confirmation est activée.');
  }

  async logout() {
    await this.supabase.signOut();
    this.userEmail.set(null);
    this.authMessage.set(null);
    localStorage.removeItem('trustdeal_user');
  }
}
