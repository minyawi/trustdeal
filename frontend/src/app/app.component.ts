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

        <div class="auth-box">
          @if (userEmail()) {
            <span class="auth-user">{{ userEmail() }}</span>
            <button class="btn btn-ghost" type="button" (click)="logout()">Se déconnecter</button>
          } @else {
            <button class="btn btn-ghost" type="button" (click)="showLogin.set(!showLogin())">
              Connexion Supabase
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
        <span>TrustDeal — démonstrateur MVP. Les scores de confiance sont explicables, jamais des garanties.</span>
        <span>Spring Boot 3 + Angular 18 + moteur de confiance local</span>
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

  constructor(private readonly supabase: SupabaseService) {}

  async ngOnInit() {
    const session = await this.supabase.getSession();
    this.userEmail.set(session?.user?.email ?? null);
    this.supabase.onAuthChange((s) => this.userEmail.set(s?.user?.email ?? null));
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
  }
}
