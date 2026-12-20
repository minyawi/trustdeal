import { CommonModule } from '@angular/common';
import { Component, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { ApiService } from '../api.service';
import { Deal, Interest } from '../models';

@Component({
  selector: 'app-deals',
  standalone: true,
  imports: [CommonModule, FormsModule, RouterLink],
  template: `
    <div class="container page">
      <section class="hero">
        <div>
          <span class="eyebrow">Moteur de confiance explicable</span>
          <h1>Les vraies promos, <span>sans les pièges.</span></h1>
          <p>
            TrustDeal vérifie la réalité de la remise (prix barré, code promo, baisse
            réelle face au prix habituel du vendeur), contrôle la confiance du marchand
            et vous explique pourquoi une offre est intéressante — ou suspecte.
          </p>
        </div>
        <aside class="hero-side">
          <div class="hero-stat">
            <strong>{{ total() }}</strong>
            <span>promos vérifiées</span>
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

        <div class="field">
          <label for="country">Pays</label>
          <select
            id="country"
            class="select"
            [ngModel]="country()"
            (ngModelChange)="country.set($event)"
          >
            <option value="FR">France</option>
            <option value="ALL">Tous les pays</option>
          </select>
        </div>

        <div class="field">
          <label for="promo">Type d'offres</label>
          <select
            id="promo"
            class="select"
            [ngModel]="promoOnly()"
            (ngModelChange)="promoOnly.set($event)"
          >
            <option [ngValue]="true">Promos vérifiées</option>
            <option [ngValue]="false">Tout le catalogue</option>
          </select>
        </div>

        <button class="btn" type="button" (click)="load(0)" [disabled]="loading()">
          {{ loading() ? 'Analyse…' : 'Filtrer' }}
        </button>
      </div>

      @if (interests().length > 0) {
        <div style="margin: 14px 0 0; display:flex; gap:8px; flex-wrap:wrap; align-items:center;">
          <span class="small muted">Mes intérêts :</span>
          @for (it of interests(); track it.id) {
            <button type="button" class="btn btn-ghost"
              [style.border-color]="selectedInterest() === it.id ? '#2563eb' : ''"
              [style.color]="selectedInterest() === it.id ? '#2563eb' : ''"
              (click)="applyInterest(it)">
              {{ it.value }}
            </button>
          }
        </div>
      }

      <div class="card panel" style="margin-top:16px;">
        <div style="display:flex; justify-content:space-between; gap:12px; align-items:center; flex-wrap:wrap;">
          <div>
            <h3 style="margin:0 0 4px;">Communauté</h3>
            <p class="small muted" style="margin:0;">{{ currentUser() ? 'Bienvenue, ' + currentUser() : 'Connecte-toi pour proposer un deal.' }}</p>
          </div>
          <div style="position:relative;">
            @if (currentUser()) {
              <button class="btn btn-ghost" type="button" (click)="userMenuOpen.set(!userMenuOpen())" style="display:flex; align-items:center; gap:8px;">
                <span style="width:28px;height:28px;border-radius:50%;background:#2563eb;color:#fff;display:inline-flex;align-items:center;justify-content:center;font-weight:700;font-size:12px;">{{ currentUser().charAt(0).toUpperCase() }}</span>
                <span style="color:#111827; font-weight:600;">{{ currentUser() }}</span>
                <span style="color:#6b7280;">▾</span>
              </button>
              @if (userMenuOpen()) {
                <div style="position:absolute; right:0; top:44px; background:#fff; border:1px solid #e5e7eb; border-radius:12px; box-shadow:0 10px 25px rgba(0,0,0,.08); min-width:220px; z-index:20; overflow:hidden;">
                  <div style="padding:10px 12px; border-bottom:1px solid #f1f5f9; font-size:12px; color:#6b7280;">Connecté en tant que<br><strong style="color:#111827;">{{ currentUser() }}</strong></div>
                  <button type="button" (click)="showSubmit.set(true); userMenuOpen.set(false)" style="display:block; width:100%; text-align:left; padding:10px 12px; background:#fff; border:0; cursor:pointer; color:#111827;">➕ Ajouter une offre</button>
                  <button type="button" (click)="logout(); userMenuOpen.set(false)" style="display:block; width:100%; text-align:left; padding:10px 12px; background:#fff; border:0; cursor:pointer; color:#dc2626;">Se déconnecter</button>
                </div>
              }
            } @else {
              <button class="btn btn-primary" type="button" (click)="login()">Se connecter</button>
            }
          </div>
        </div>

        @if (showSubmit() && currentUser()) {
          <div style="margin-top:14px; display:grid; gap:10px;">
            <div class="notice" style="margin:0;">L'offre est acceptée seulement si elle n'existe pas déjà et si c'est un vrai bon deal (prix barré + remise >= 20%).</div>
            <input class="input" placeholder="Titre du deal" [ngModel]="sTitle()" (ngModelChange)="sTitle.set($event)" />
            <input class="input" placeholder="URL du produit (https://...)" [ngModel]="sUrl()" (ngModelChange)="sUrl.set($event)" />
            <div style="display:grid; grid-template-columns: repeat(auto-fit,minmax(160px,1fr)); gap:10px;">
              <input class="input" type="number" step="0.01" placeholder="Prix actuel (€)" [ngModel]="sPrice()" (ngModelChange)="sPrice.set($event)" />
              <input class="input" type="number" step="0.01" placeholder="Ancien prix barré (€)" [ngModel]="sListPrice()" (ngModelChange)="sListPrice.set($event)" />
              <input class="input" placeholder="Marchand (optionnel)" [ngModel]="sMerchant()" (ngModelChange)="sMerchant.set($event)" />
              <select class="select" [ngModel]="sCategory()" (ngModelChange)="sCategory.set($event)">
                <option value="">Catégorie (optionnel)</option>
                @for (cat of categories; track cat) { <option [value]="cat">{{ cat }}</option> }
              </select>
            </div>
            <input class="input" placeholder="Image URL (optionnel)" [ngModel]="sImageUrl()" (ngModelChange)="sImageUrl.set($event)" />
            <div style="display:flex; gap:10px; align-items:center; flex-wrap:wrap;">
              <button class="btn btn-primary" type="button" (click)="submitDeal()" [disabled]="submitBusy()">{{ submitBusy() ? 'Vérification…' : 'Soumettre le deal' }}</button>
              @if (submitMsg()) {
                <span [style.color]="submitOk() ? '#16a34a' : '#dc2626'" style="font-size:13px;">{{ submitMsg() }}</span>
              }
            </div>
          </div>
        }
      </div>

      <div class="section-head">
        <div>
          <h2>{{ promoOnly() ? 'Promotions vérifiées' : 'Catalogue complet' }}</h2>
          <p>
            Score = remise réelle + confiance vendeur + correspondance avec vos intérêts.
            Une remise n'est retenue que si elle est prouvée (prix barré, code promo ou baisse réelle).
            @if (sources().length > 0) {
              · Sources actives : {{ sources().join(', ') }}
            }
          </p>
        </div>
        <div style="display: flex; align-items: center; gap: 8px; flex-wrap: wrap">
          <button class="btn btn-ghost" type="button" (click)="load(page())" [disabled]="loading()">
            {{ loading() ? 'Chargement…' : 'Rafraîchir' }}
          </button>
          <button class="btn btn-ghost" type="button" (click)="toggleAlerts()">
            {{ alertsEnabled() ? '🔔 Alertes actives' : '🔕 Activer alertes' }}
          </button>
          <button class="btn btn-ghost" type="button" (click)="reset()">Réinitialiser</button>
        </div>
      </div>

      @if (error()) {
        <div class="empty">{{ error() }}</div>
      } @else if (loading()) {
        <div class="empty">Analyse des offres et vérification des vendeurs…</div>
      } @else if (deals().length === 0) {
        <div class="empty">
          @if (promoOnly()) {
            Aucune promotion vérifiée pour le moment. Les prix sont relevés chaque jour :
            une offre apparaîtra ici dès qu'une remise réelle sera détectée.
            <div style="margin-top: 12px">
              <button class="btn btn-ghost" type="button" (click)="showCatalog()">
                Voir tout le catalogue
              </button>
            </div>
          } @else {
            Aucune offre ne correspond à ces filtres. Élargissez le budget ou la catégorie.
          }
        </div>
      } @else {
        <div class="deals-grid">
          @for (deal of deals(); track deal.offerId) {
            <a class="deal-card" [class.risky]="deal.suspicious" [routerLink]="['/deals', deal.offerId]">
              <div class="deal-media" [style.background]="'#ffffff'"
                   style="border-radius:12px; overflow:hidden; margin-bottom:12px; aspect-ratio: 4/3; display:flex; align-items:center; justify-content:center; border:1px solid #eef2f7;">
                @if (deal.imageUrl) {
                  <img [src]="deal.imageUrl" [alt]="deal.title" loading="lazy"
                       (error)="$any($event.target).style.display='none'; $any($event.target).nextElementSibling.style.display='flex'"
                       style="width:100%; height:100%; object-fit:contain; display:block; padding:10px; background:#fff;" />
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
                  {{ trustLabel(deal.trustLevel) }}
                </span>
              </div>

              <div class="flags" style="margin-bottom: 8px; align-items:center;">
                @if ($any(deal).hotLevel === 'SUPER_HOT') {
                  <span class="badge" style="background:#fee2e2;color:#b91c1c;border:1px solid #fecaca;">🔥 SUPER HOT</span>
                } @else if ($any(deal).hotLevel === 'HOT') {
                  <span class="badge" style="background:#fff7ed;color:#c2410c;border:1px solid #fed7aa;">🔥 HOT</span>
                }
                @if (deal.promo) { <span class="badge good">{{ promoLabel(deal) }}</span> }
                <span class="flag">{{ deal.category || 'Divers' }} · {{ countryLabel(deal.country) }}</span>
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

              <div class="deal-footer" style="align-items:center;">
                <div style="display:flex; gap:8px; align-items:center; flex-wrap:wrap;">
                  <span class="score-ring">Score <b>{{ deal.dealScore | number: '1.0-0' }}</b>/100</span>
                  <span class="small muted">Confiance {{ deal.trustScore | number: '1.0-0' }}/100</span>
                </div>
                <span class="btn btn-primary" style="padding:8px 12px; font-size:13px;">Voir le deal</span>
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

  readonly categories = [
    'High-Tech',
    'Gaming',
    'Maison',
    'Mode',
    'Beauté & Santé',
    'Alimentation',
    'Sport',
    'Voyage',
    'Auto',
    'Culture & Loisirs',
    'Enfants',
    'Animaux',
    'Jardin & Bricolage',
    'Services',
    'Divers'
  ];

  readonly deals = signal<Deal[]>([]);
  readonly loading = signal(false);
  readonly error = signal<string | null>(null);

  readonly q = signal('');
  readonly category = signal('');
  readonly maxPrice = signal<number | null>(null);
  readonly minTrust = signal<string>('');
  readonly country = signal<string>('FR');
  readonly promoOnly = signal<boolean>(true);

  readonly syncing = signal(false);
  readonly syncMessage = signal<string | null>(null);
  readonly sources = signal<string[]>([]);
  readonly interests = signal<Interest[]>([]);
  readonly selectedInterest = signal<number | null>(null);
  readonly alertsEnabled = signal(false);
  private alertSource: EventSource | null = null;

  readonly userMenuOpen = signal(false);

  readonly currentUser = signal<string>(localStorage.getItem('trustdeal_user') || '');
  readonly showSubmit = signal(false);
  readonly submitBusy = signal(false);
  readonly submitMsg = signal<string | null>(null);
  readonly submitOk = signal<boolean | null>(null);
  readonly sTitle = signal('');
  readonly sUrl = signal('');
  readonly sPrice = signal<number | null>(null);
  readonly sListPrice = signal<number | null>(null);
  readonly sMerchant = signal('');
  readonly sCategory = signal('');
  readonly sImageUrl = signal('');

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
    this.loadInterests();
    this.load();
  }

  loadInterests(): void {
    this.api.getInterests().subscribe({
      next: (items) => this.interests.set(items.filter(i => i.active)),
      error: () => this.interests.set([]),
    });
  }

  applyInterest(interest: Interest): void {
    if (this.selectedInterest() === interest.id) {
      this.selectedInterest.set(null);
      this.q.set('');
      this.category.set('');
      this.load(0);
      return;
    }
    this.selectedInterest.set(interest.id);
    if (interest.type === 'CATEGORY') {
      this.category.set(interest.value);
      this.q.set('');
    } else {
      this.q.set(interest.value);
      this.category.set('');
    }
    if (interest.maxPrice != null) this.maxPrice.set(interest.maxPrice);
    this.load(0);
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
        promoOnly: this.promoOnly(),
        country: this.country(),
        interestId: this.selectedInterest(),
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

  login(): void {
    const name = prompt('Ton pseudo (pour publier un deal) :', this.currentUser() || '');
    if (name === null) return;
    const v = name.trim();
    if (!v) { localStorage.removeItem('trustdeal_user'); this.currentUser.set(''); return; }
    localStorage.setItem('trustdeal_user', v);
    this.currentUser.set(v);
  }

  logout(): void {
    localStorage.removeItem('trustdeal_user');
    this.currentUser.set('');
    this.showSubmit.set(false);
  }

  submitDeal(): void {
    if (!this.currentUser()) { this.submitOk.set(false); this.submitMsg.set('Connecte-toi pour proposer un deal.'); return; }
    this.submitBusy.set(true); this.submitMsg.set(null); this.submitOk.set(null);
    this.api.submitDeal({
      title: this.sTitle().trim(),
      url: this.sUrl().trim(),
      price: this.sPrice(),
      listPrice: this.sListPrice(),
      merchantName: this.sMerchant().trim() || null,
      category: this.sCategory() || null,
      imageUrl: this.sImageUrl().trim() || null
    }, this.currentUser()).subscribe({
      next: (res) => {
        this.submitBusy.set(false);
        this.submitOk.set(!!res?.accepted);
        this.submitMsg.set(res?.message || (res?.accepted ? 'Deal ajouté.' : 'Deal refusé.'));
        if (res?.accepted) {
          this.sTitle.set(''); this.sUrl.set(''); this.sPrice.set(null); this.sListPrice.set(null); this.sMerchant.set(''); this.sImageUrl.set('');
          this.load(0);
        }
      },
      error: (e) => {
        this.submitBusy.set(false); this.submitOk.set(false);
        this.submitMsg.set(e?.error?.message || "Erreur lors de la soumission du deal.");
      }
    });
  }

  toggleAlerts(): void {
    if (this.alertsEnabled()) {
      this.alertSource?.close();
      this.alertSource = null;
      this.alertsEnabled.set(false);
      return;
    }
    if (!("Notification" in window)) {
      this.error.set("Les notifications ne sont pas supportées par ce navigateur.");
      return;
    }
    Notification.requestPermission().then((perm) => {
      if (perm !== 'granted') {
        this.error.set("Permission notification refusée.");
        return;
      }
      this.alertSource?.close();
      this.alertSource = new EventSource('/api/alerts/stream');
      this.alertSource.addEventListener('deal', (ev: MessageEvent) => {
        try {
          const d = JSON.parse(ev.data);
          const n = new Notification('🔥 Nouveau deal hot', { body: `${d.title} — ${d.merchant} (${d.price}€)` });
          n.onclick = () => window.focus();
          this.load(this.page());
        } catch {}
      });
      this.alertSource.onerror = () => {
        // navigateur reconnecte automatiquement; on garde l'état
      };
      this.alertsEnabled.set(true);
    });
  }

  reset(): void {
    this.q.set('');
    this.category.set('');
    this.maxPrice.set(null);
    this.minTrust.set('');
    this.country.set('FR');
    this.promoOnly.set(true);
    this.syncMessage.set(null);
    this.load();
  }

  showCatalog(): void {
    this.promoOnly.set(false);
    this.load(0);
  }

  promoLabel(deal: Deal): string {
    if (deal.promoType === 'CODE_PROMO') return '🏷️ Code promo';
    if (deal.promoType === 'PRIX_BARRE') return '✅ Prix barré';
    if (deal.promoType === 'BAISSE_PRIX') return '✅ Baisse de prix';
    return '✅ Promo vérifiée';
  }

  countryLabel(country?: string | null): string {
    if (!country) return 'Pays inconnu';
    if (country === 'FR') return 'France';
    if (country === 'GB') return 'Royaume-Uni';
    if (country === 'DE') return 'Allemagne';
    if (country === 'BE') return 'Belgique';
    if (country === 'ES') return 'Espagne';
    if (country === 'IT') return 'Italie';
    if (country === 'US') return 'États-Unis';
    return country;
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

  trustLabel(level: string): string {
    if (level === 'FAIBLE') return 'Confiance élevée';
    if (level === 'MOYEN') return 'Confiance moyenne';
    return 'Confiance à vérifier';
  }
}
