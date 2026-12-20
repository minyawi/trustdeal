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
            <button class="btn btn-ghost" type="button" (click)="menuOpen.set(!menuOpen())" style="display:flex;align-items:center;gap:8px;">
              <span style="width:28px;height:28px;border-radius:50%;background:#2563eb;color:#fff;display:inline-flex;align-items:center;justify-content:center;font-weight:700;font-size:12px;">{{ (userEmail() || 'U').charAt(0).toUpperCase() }}</span>
              <span class="auth-user" style="max-width:160px;">{{ userEmail() }}</span>
              <span style="color:#6b7280;">▾</span>
            </button>
            @if (menuOpen()) {
              <div style="position:absolute; right:0; top:44px; background:#fff; border:1px solid #e5e7eb; border-radius:12px; box-shadow:0 10px 25px rgba(0,0,0,.08); min-width:220px; z-index:30; overflow:hidden;">
                <div style="padding:10px 12px; border-bottom:1px solid #f1f5f9; font-size:12px; color:#6b7280;">Connecté<br><strong style="color:#111827;">{{ userEmail() }}</strong></div>
                <a routerLink="/" [queryParams]="{submit:'1'}" (click)="menuOpen.set(false)" style="display:block; padding:10px 12px; color:#111827; text-decoration:none;">➕ Ajouter une offre</a>
                <button type="button" (click)="logout(); menuOpen.set(false)" style="display:block; width:100%; text-align:left; padding:10px 12px; background:#fff; border:0; cursor:pointer; color:#dc2626;">Se déconnecter</button>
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
