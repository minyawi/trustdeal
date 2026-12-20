import { Component, OnInit, signal } from '@angular/core';
import { RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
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
            <button class="btn btn-ghost" type="button" (click)="menuOpen.set(!menuOpen())" style="display:flex;align-items:center;gap:8px; padding:6px 10px;">
              <span style="width:30px;height:30px;border-radius:50%;background:linear-gradient(135deg,#2563eb,#7c3aed);color:#fff;display:inline-flex;align-items:center;justify-content:center;font-weight:700;font-size:12px;">{{ displayName().charAt(0).toUpperCase() }}</span>
              <span style="max-width:140px; overflow:hidden; text-overflow:ellipsis; white-space:nowrap; color:#111827; font-weight:600; font-size:14px;">{{ displayName() }}</span>
              <span style="color:#6b7280;">▾</span>
            </button>
            @if (menuOpen()) {
              <div style="position:absolute; right:0; top:48px; background:#fff; border:1px solid #e5e7eb; border-radius:14px; box-shadow:0 12px 30px rgba(0,0,0,.10); min-width:260px; z-index:30; overflow:hidden;">
                <div style="padding:14px; border-bottom:1px solid #f1f5f9; display:flex; gap:12px; align-items:center;">
                  <div style="width:42px;height:42px;border-radius:50%;background:linear-gradient(135deg,#2563eb,#7c3aed);color:#fff;display:flex;align-items:center;justify-content:center;font-weight:700;">{{ displayName().charAt(0).toUpperCase() }}</div>
                  <div style="min-width:0;">
                    <div style="font-weight:700; color:#111827;">{{ displayName() }}</div>
                    <div style="font-size:12px; color:#6b7280; overflow:hidden; text-overflow:ellipsis;">{{ userEmail() }}</div>
                    <div style="margin-top:4px;"><span style="font-size:11px; background:#eff6ff; color:#2563eb; padding:2px 8px; border-radius:999px;">Membre TrustDeal</span></div>
                  </div>
                </div>
                <a routerLink="/" [queryParams]="{submit:'1'}" (click)="menuOpen.set(false)" style="display:block; padding:11px 14px; color:#111827; text-decoration:none;">➕ Poster un deal</a>
                <a routerLink="/interests" (click)="menuOpen.set(false)" style="display:block; padding:11px 14px; color:#111827; text-decoration:none;">⭐ Mes intérêts</a>
                <a routerLink="/merchants" (click)="menuOpen.set(false)" style="display:block; padding:11px 14px; color:#111827; text-decoration:none;">🛡️ Vendeurs de confiance</a>
                <div style="border-top:1px solid #f1f5f9;"></div>
                <button type="button" (click)="logout(); menuOpen.set(false)" style="display:block; width:100%; text-align:left; padding:11px 14px; background:#fff; border:0; cursor:pointer; color:#dc2626;">Se déconnecter</button>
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

  constructor(private readonly supabase: SupabaseService) {}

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
