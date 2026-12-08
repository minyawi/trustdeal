import { CommonModule } from '@angular/common';
import { Component, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { ApiService } from '../api.service';
import { Deal } from '../models';

@Component({
  selector: 'app-deals',
  standalone: true,
  imports: [CommonModule, FormsModule, RouterLink],
  template: `
    <div class="container page">
      <section class="hero">
        <div>
          <span class="eyebrow">Moteur de confiance explicable</span>
          <h1>Les bons plans, <span>sans les pièges.</span></h1>
          <p>
            TrustDeal compare chaque offre au prix médian des 90 derniers jours, vérifie
            l'identité et la réputation du vendeur, puis vous explique pourquoi une offre
            est intéressante — ou suspecte.
          </p>
        </div>
        <aside class="hero-side">
          <div class="hero-stat">
            <strong>{{ total() }}</strong>
            <span>offres analysées</span>
          </div>
          <div class="hero-stat">
            <strong>{{ safeCount() }}</strong>
            <span>à confiance faible ou moyenne</span>
          </div>
          <div class="hero-stat">
            <strong>{{ riskyCount() }}</strong>
            <span>offres signalées à risque</span>
          </div>
        </aside>
      </section>

      <div class="card filters">
        <div class="field" style="grid-column: span 2">
          <label for="q">Recherche</label>
          <input
            id="q"
            class="input"
            placeholder="Casque, Sony, café, yoga…"
            [ngModel]="q()"
            (ngModelChange)="q.set($event)"
            (keyup.enter)="load()"
          />
        </div>

        <div class="field">
          <label for="category">Catégorie</label>
          <select
            id="category"
            class="select"
            [ngModel]="category()"
            (ngModelChange)="category.set($event)"
          >
            <option value="">Toutes</option>
            @for (c of categories; track c) {
              <option [value]="c">{{ c }}</option>
            }
          </select>
        </div>

        <div class="field">
          <label for="maxPrice">Budget max (€)</label>
          <input
            id="maxPrice"
            class="input"
            type="number"
            min="0"
            placeholder="500"
            [ngModel]="maxPrice()"
            (ngModelChange)="maxPrice.set($event)"
          />
        </div>

        <div class="field">
          <label for="minTrust">Confiance min.</label>
          <select
            id="minTrust"
            class="select"
            [ngModel]="minTrust()"
            (ngModelChange)="minTrust.set($event)"
          >
            <option value="">Toutes</option>
            <option value="60">≥ 60 (moyenne)</option>
            <option value="80">≥ 80 (faible risque)</option>
          </select>
        </div>

        <button class="btn" type="button" (click)="load(0)" [disabled]="loading()">
          {{ loading() ? 'Analyse…' : 'Filtrer' }}
        </button>
      </div>

      <div class="section-head">
        <div>
          <h2>Classement des bons plans</h2>
          <p>
            Score = remise réelle + confiance vendeur + correspondance avec vos intérêts.
            @if (sources().length > 0) {
              · Sources actives : {{ sources().join(', ') }}
            }
          </p>
        </div>
        <div style="display: flex; align-items: center; gap: 8px; flex-wrap: wrap">
          <button class="btn btn-ghost" type="button" (click)="load(page())" [disabled]="loading()">
            {{ loading() ? 'Chargement…' : 'Rafraîchir' }}
          </button>
          <button class="btn btn-ghost" type="button" (click)="reset()">Réinitialiser</button>
        </div>
      </div>

      @if (error()) {
        <div class="empty">{{ error() }}</div>
      } @else if (loading()) {
        <div class="empty">Analyse des offres et vérification des vendeurs…</div>
      } @else if (deals().length === 0) {
        <div class="empty">Aucune offre ne correspond à ces filtres. Élargissez le budget ou la catégorie.</div>
      } @else {
        <div class="deals-grid">
          @for (deal of deals(); track deal.offerId) {
            <a class="deal-card" [class.risky]="deal.suspicious" [routerLink]="['/deals', deal.offerId]">
              <div class="deal-media" [style.background]="'linear-gradient(135deg,#eef2ff,#f8fafc)'"
                   style="border-radius:12px; overflow:hidden; margin-bottom:12px; aspect-ratio: 16/9; display:flex; align-items:center; justify-content:center;">
                @if (deal.imageUrl) {
                  <img [src]="deal.imageUrl" [alt]="deal.title" loading="lazy"
                       (error)="$any($event.target).style.display='none'; $any($event.target).nextElementSibling.style.display='flex'"
                       style="width:100%; height:100%; object-fit:cover; display:block;" />
                  <div style="display:none; width:100%; height:100%; align-items:center; justify-content:center; padding:16px; text-align:center;">
                    <div>
                      <div style="font-weight:700; font-size:18px;">{{ deal.merchantName }}</div>
                      <div class="small muted">{{ deal.category || 'Bon plan' }}</div>
                    </div>
                  </div>
                } @else {
                  <div style="display:flex; width:100%; height:100%; align-items:center; justify-content:center; padding:16px; text-align:center;">
                    <div>
                      <div style="font-weight:700; font-size:18px;">{{ deal.merchantName }}</div>
                      <div class="small muted">{{ deal.category || 'Bon plan' }}</div>
                    </div>
                  </div>
                }
              </div>
              <div class="deal-top">
                <div>
                  <h3>{{ deal.title }}</h3>
                  <div class="deal-meta">{{ deal.brand }} · {{ deal.merchantName }}</div>
                </div>
                <span class="badge" [class]="'badge ' + trustClass(deal.trustLevel)">
                  Confiance {{ deal.trustLevel | lowercase }}
                </span>
              </div>

              <div class="price-row">
                <span class="price">{{ deal.price | number: '1.2-2' }} €</span>
                @if (deal.discountPct > 0) {
                  <span class="price-old">{{ deal.referencePrice | number: '1.2-2' }} €</span>
                  <span class="chip">-{{ deal.discountPct | number: '1.0-1' }} %</span>
                }
              </div>
              <div class="price-total">
                Prix total {{ deal.totalPrice | number: '1.2-2' }} € (livraison incluse)
                @if (deal.couponCode) {
                  · code <strong>{{ deal.couponCode }}</strong>
                }
              </div>

              <p class="deal-explanation">{{ deal.explanation }}</p>

              @if (deal.flags.length > 0) {
                <div class="flags">
                  @for (flag of deal.flags.slice(0, 3); track flag) {
                    <span class="flag">{{ flag }}</span>
                  }
                </div>
              }

              <div class="deal-footer">
                <span class="score-ring">Score deal <b>{{ deal.dealScore | number: '1.0-1' }}</b>/100</span>
                <span class="small muted">{{ deal.trustScore | number: '1.0-0' }}/100 vendeur</span>
              </div>
            </a>
          }
        </div>

        <div style="display:flex; align-items:center; justify-content:space-between; gap:12px; margin-top:20px; flex-wrap:wrap;">
          <span class="small muted">Page {{ page() + 1 }} / {{ totalPages() }} · {{ total() }} offres</span>
          <div style="display:flex; gap:8px;">
            <button class="btn btn-ghost" type="button" (click)="load(page() - 1)" [disabled]="loading() || page() === 0">Précédent</button>
            <button class="btn btn-ghost" type="button" (click)="load(page() + 1)" [disabled]="loading() || page() + 1 >= totalPages()">Suivant</button>
          </div>
        </div>
      }
    </div>
  `,
})
export class DealsComponent {
  private readonly api = inject(ApiService);

  readonly categories = ['High-Tech', 'Gaming', 'Maison', 'Livres', 'Sport'];

  readonly deals = signal<Deal[]>([]);
  readonly loading = signal(false);
  readonly error = signal<string | null>(null);

  readonly q = signal('');
  readonly category = signal('');
  readonly maxPrice = signal<number | null>(null);
  readonly minTrust = signal<string>('');

  readonly syncing = signal(false);
  readonly syncMessage = signal<string | null>(null);
  readonly sources = signal<string[]>([]);

  readonly page = signal(0);
  readonly pageSize = 20;
  readonly total = signal(0);
  readonly totalPages = signal(1);

  readonly safeCount = computed(
    () => this.deals().filter((d) => d.trustLevel !== 'ÉLEVÉ' && !d.suspicious).length,
  );
  readonly riskyCount = computed(() => this.deals().filter((d) => d.suspicious).length);

  constructor() {
    this.loadSources();
    this.load();
  }

  loadSources(): void {
    this.api.getIngestionSources().subscribe({
      next: (sources) => this.sources.set(sources),
      error: () => this.sources.set([]),
    });
  }

  load(page = 0): void {
    this.loading.set(true);
    this.error.set(null);
    this.page.set(page);

    this.api
      .listDeals({
        q: this.q().trim() || undefined,
        category: this.category() || undefined,
        maxPrice: this.maxPrice() != null && this.maxPrice()! > 0 ? this.maxPrice() : null,
        minTrust: this.minTrust() ? Number(this.minTrust()) : null,
        page,
        size: this.pageSize,
      })
      .subscribe({
        next: (res: any) => {
          const items = Array.isArray(res) ? res : (res.items ?? []);
          const total = Array.isArray(res) ? res.length : (res.total ?? items.length);
          const totalPages = Array.isArray(res) ? 1 : (res.totalPages ?? 1);
          const page = Array.isArray(res) ? 0 : (res.page ?? 0);
          this.deals.set(items);
          this.total.set(total);
          this.totalPages.set(totalPages);
          this.page.set(page);
          this.loading.set(false);
        },
        error: () => {
          this.error.set(
            "Impossible de charger les offres. Vérifiez que l'API Spring Boot tourne sur le port 8080.",
          );
          this.loading.set(false);
        },
      });
  }

  reset(): void {
    this.q.set('');
    this.category.set('');
    this.maxPrice.set(null);
    this.minTrust.set('');
    this.syncMessage.set(null);
    this.load();
  }

  sync(): void {
    this.syncing.set(true);
    this.syncMessage.set(null);

    this.api.runIngestion().subscribe({
      next: () => {
        this.syncMessage.set('Collecte lancée en arrière-plan. Rafraîchissement dans quelques secondes…');
        this.syncing.set(false);
        setTimeout(() => this.load(this.page()), 4000);
        setTimeout(() => this.load(this.page()), 12000);
      },
      error: (err) => {
        this.syncing.set(false);
        if (err?.status === 409) {
          this.syncMessage.set('Une collecte est déjà en cours.');
        } else {
          this.syncMessage.set('Collecte impossible : vérifiez que l’API tourne.');
        }
      },
    });
  }

  trustClass(level: string): string {
    if (level === 'FAIBLE') return 'good';
    if (level === 'MOYEN') return 'warn';
    return 'bad';
  }
}
