import { CommonModule } from '@angular/common';
import { Component, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { ApiService } from '../api.service';
import { DealDetail } from '../models';

@Component({
  selector: 'app-deal-detail',
  standalone: true,
  imports: [CommonModule, RouterLink, FormsModule],
  template: `
    <div class="container page">
      <a class="small muted" routerLink="/">← Retour aux bons plans</a>

      @if (loading()) {
        <div class="empty" style="margin-top: 18px">Analyse de l'offre et du vendeur…</div>
      } @else if (error()) {
        <div class="empty" style="margin-top: 18px">{{ error() }}</div>
      } @else {
        @if (detail(); as d) {
        <div class="section-head" style="margin-top: 16px">
          <div>
            <h2>{{ d.deal.title }}</h2>
            <p>
              {{ d.deal.brand }} · {{ d.deal.category }} · vendu par
              <strong>{{ d.deal.merchantName }}</strong> ({{ d.deal.merchantDomain }})
              @if (d.deal.country) {
                · {{ countryLabel(d.deal.country) }}
              }
            </p>
          </div>
          <span class="badge" [class]="'badge ' + trustClass(d.deal.trustLevel)">
            {{ trustLabel(d.deal.trustLevel) }}
          </span>
        </div>

        <div class="detail-grid">
          <div style="display: grid; gap: 18px">
            <section class="card panel">
              <div class="price-row">
                <span class="price">{{ d.deal.price | number: '1.2-2' }} €</span>
                @if (d.deal.discountPct > 0) {
                  <span class="price-old">{{ d.deal.referencePrice | number: '1.2-2' }} €</span>
                  <span class="chip">
                    -{{ d.deal.discountPct | number: '1.0-1' }} %
                    {{ d.deal.promoType === 'PRIX_BARRE' ? 'vs prix barré' : 'vs prix habituel' }}
                  </span>
                }
              </div>
              @if (d.deal.promo) {
                <div class="flags" style="margin-top: 10px">
                  <span class="badge good">{{ promoLabel(d.deal) }}</span>
                  <span class="flag">{{ countryLabel(d.deal.country) }}</span>
                </div>
              }
              <p class="small muted" style="margin: 6px 0 0">
                Prix total {{ d.deal.totalPrice | number: '1.2-2' }} € (livraison
                {{ d.deal.shipping | number: '1.2-2' }} € incluse)
                @if (d.deal.couponCode) {
                  · code promo <strong>{{ d.deal.couponCode }}</strong>
                }
              </p>

              <p class="deal-explanation" style="margin-top: 14px">{{ d.deal.explanation }}</p>

              @if (d.deal.flags.length > 0) {
                <div class="flags" style="margin-top: 12px">
                  @for (flag of d.deal.flags; track flag) {
                    <span class="flag">{{ flag }}</span>
                  }
                </div>
              }

              @if (d.deal.suspicious) {
                <div class="notice danger" style="margin-top: 14px">
                  Cette offre combine une remise anormale et des signaux de confiance faibles.
                  Ne payez jamais par virement ou hors plateforme sans vérification.
                </div>
              } @else {
                <div class="notice" style="margin-top: 14px">
                  Offre cohérente avec l'historique de prix. La confiance reste un indicateur,
                  pas une garantie : vérifiez les conditions de retour avant d'acheter.
                </div>
              }

              <div style="display: flex; gap: 10px; flex-wrap: wrap; margin-top: 16px; align-items:center;">
                <a class="btn" [href]="d.deal.url" target="_blank" rel="noopener">
                  {{ d.deal.urlVerified ? "Voir l'offre" : "Rechercher chez le marchand" }}
                </a>
                @if (!d.deal.urlVerified) {
                  <span class="small muted">Lien produit exact non confirmé — recherche marchand proposée.</span>
                }
                <span class="btn btn-ghost" style="cursor: default">
                  Score deal {{ d.deal.dealScore | number: '1.0-1' }}/100
                </span>
              </div>
            </section>

            <section class="card panel">
              <div style="display:flex; justify-content:space-between; gap:16px; align-items:flex-start; flex-wrap:wrap;">
                <div>
                  <h3>Communauté</h3>
                  <h2 style="font-size:16px">Température <span [style.color]="(d.social?.temperature ?? 0) >= 0 ? '#16a34a' : '#dc2626'">{{ (d.social?.temperature ?? 0) > 0 ? '+' : '' }}{{ d.social?.temperature ?? 0 }}°</span></h2>
                  <p class="small muted" style="margin:6px 0 0">{{ d.social?.hotVotes ?? 0 }} votes hot · {{ d.social?.coldVotes ?? 0 }} votes cold · {{ d.social?.commentsCount ?? (d.comments?.length ?? 0) }} commentaires</p>
                </div>
                <div style="display:flex; gap:8px; flex-wrap:wrap;">
                  <button class="btn" type="button" (click)="vote(1)" [style.opacity]="d.social?.myVote === 1 ? '1' : '0.85'">🔥 Hot</button>
                  <button class="btn btn-ghost" type="button" (click)="vote(-1)" [style.opacity]="d.social?.myVote === -1 ? '1' : '0.85'">❄️ Cold</button>
                </div>
              </div>

              <div style="margin-top:16px; display:grid; gap:10px;">
                <label style="font-size:13px; font-weight:600; color:#374151;" for="comment">Ajouter un commentaire</label>
                <textarea id="comment" class="input" rows="3" style="color:#111827; background:#fff;" [ngModel]="commentText()" (ngModelChange)="commentText.set($event)" placeholder="Partage ton avis sur ce deal (prix, livraison, fiabilité...)"></textarea>
                <div style="display:flex; gap:8px; align-items:center; flex-wrap:wrap;">
                  <input class="input" style="max-width:220px; color:#111827; background:#fff;" [ngModel]="authorName()" (ngModelChange)="authorName.set($event)" placeholder="Ton nom (optionnel)" />
                  <button class="btn btn-primary" type="button" (click)="submitComment()" [disabled]="commentBusy() || !commentText().trim()">{{ commentBusy() ? 'Envoi…' : 'Publier' }}</button>
                </div>
                @if (commentError()) { <div class="small" style="color:#dc2626">{{ commentError() }}</div> }
              </div>

              <div style="margin-top:18px; display:grid; gap:14px;">
                @for (c of rootComments(); track c.id) {
                  <div style="border:1px solid #e6e8ee; border-radius:14px; padding:14px; background:#ffffff; box-shadow:0 1px 2px rgba(15,23,42,.04);">
                    <div style="display:flex; gap:12px; align-items:flex-start;">
                      <div style="width:38px;height:38px;border-radius:50%;background:linear-gradient(135deg,#2563eb,#7c3aed);color:#fff;display:flex;align-items:center;justify-content:center;font-weight:700;flex:0 0 38px;">
                        {{ (c.authorName || 'U').charAt(0).toUpperCase() }}
                      </div>
                      <div style="flex:1; min-width:0;">
                        <div style="display:flex; justify-content:space-between; gap:8px; flex-wrap:wrap; align-items:center;">
                          <div style="display:flex; gap:8px; align-items:center; flex-wrap:wrap;">
                            <strong style="color:#111827; font-size:14px;">{{ c.authorName || 'Utilisateur' }}</strong>
                            <span style="font-size:12px; color:#6b7280; background:#f3f4f6; padding:2px 8px; border-radius:999px;">Membre</span>
                          </div>
                          <span style="font-size:12px; color:#6b7280;">{{ c.createdAt | date:'dd/MM/yyyy à HH:mm' }}</span>
                        </div>
                        <p style="margin:8px 0 0; white-space:pre-wrap; color:#1f2937; line-height:1.55; font-size:14px;">{{ c.content }}</p>
                        <div style="display:flex; gap:10px; margin-top:10px; align-items:center; flex-wrap:wrap;">
                          <button type="button" class="btn btn-ghost" style="padding:6px 10px; font-size:12px;" (click)="likeComment(c.id)">
                            {{ c.likedByMe ? '❤️' : '🤍' }} J'aime {{ c.likes || 0 }}
                          </button>
                          <button type="button" class="btn btn-ghost" style="padding:6px 10px; font-size:12px;" (click)="startReply(c.id)">💬 Répondre</button>
                        </div>

                        @if (replyTo() === c.id) {
                          <div style="margin-top:10px; display:grid; gap:8px;">
                            <textarea class="input" rows="2" style="color:#111827; background:#fff;" [ngModel]="replyText()" (ngModelChange)="replyText.set($event)" placeholder="Votre réponse..."></textarea>
                            <div style="display:flex; gap:8px;">
                              <button type="button" class="btn btn-primary" style="padding:7px 12px; font-size:12px;" (click)="submitReply(c.id)" [disabled]="commentBusy() || !replyText().trim()">Répondre</button>
                              <button type="button" class="btn btn-ghost" style="padding:7px 12px; font-size:12px;" (click)="replyTo.set(null)">Annuler</button>
                            </div>
                          </div>
                        }

                        @if (repliesFor(c.id).length > 0) {
                          <div style="margin-top:12px; display:grid; gap:10px; padding-left:10px; border-left:2px solid #e5e7eb;">
                            @for (r of repliesFor(c.id); track r.id) {
                              <div style="background:#f9fafb; border:1px solid #eef0f3; border-radius:12px; padding:10px 12px;">
                                <div style="display:flex; gap:10px; align-items:flex-start;">
                                  <div style="width:30px;height:30px;border-radius:50%;background:#e5e7eb;color:#374151;display:flex;align-items:center;justify-content:center;font-weight:700;flex:0 0 30px;font-size:12px;">
                                    {{ (r.authorName || 'U').charAt(0).toUpperCase() }}
                                  </div>
                                  <div style="flex:1; min-width:0;">
                                    <div style="display:flex; justify-content:space-between; gap:8px; flex-wrap:wrap;">
                                      <strong style="color:#111827; font-size:13px;">{{ r.authorName || 'Utilisateur' }}</strong>
                                      <span style="font-size:11px; color:#6b7280;">{{ r.createdAt | date:'dd/MM/yyyy à HH:mm' }}</span>
                                    </div>
                                    <p style="margin:6px 0 0; white-space:pre-wrap; color:#1f2937; line-height:1.5; font-size:13px;">{{ r.content }}</p>
                                    <div style="margin-top:8px;">
                                      <button type="button" class="btn btn-ghost" style="padding:4px 8px; font-size:11px;" (click)="likeComment(r.id)">
                                        {{ r.likedByMe ? '❤️' : '🤍' }} J'aime {{ r.likes || 0 }}
                                      </button>
                                    </div>
                                  </div>
                                </div>
                              </div>
                            }
                          </div>
                        }
                      </div>
                    </div>
                  </div>
                } @empty {
                  <div style="border:1px dashed #d1d5db; border-radius:14px; padding:18px; background:#fafafa; color:#4b5563;">
                    Aucun commentaire pour le moment. Sois le premier à donner ton avis.
                  </div>
                }
              </div>
            </section>

            <section class="card panel">
              <h3>Historique de prix — 90 jours</h3>
              <h2 style="font-size: 16px">
                Médiane {{ median() | number: '1.2-2' }} € ·
                min {{ chartMin() | number: '1.2-2' }} € ·
                max {{ chartMax() | number: '1.2-2' }} €
              </h2>

              <div class="chart-wrap">
                <svg class="chart" viewBox="0 0 600 200" role="img" aria-label="Historique de prix">
                  <defs>
                    <linearGradient id="priceFill" x1="0" y1="0" x2="0" y2="1">
                      <stop offset="0%" stop-color="#6c8cff" stop-opacity="0.35" />
                      <stop offset="100%" stop-color="#6c8cff" stop-opacity="0" />
                    </linearGradient>
                  </defs>

                  <line x1="10" y1="180" x2="590" y2="180" stroke="#26325a" stroke-width="1" />
                  <line x1="10" y1="100" x2="590" y2="100" stroke="#26325a" stroke-width="1" stroke-dasharray="4 5" />

                  @if (areaPoints()) {
                    <polygon [attr.points]="areaPoints()" fill="url(#priceFill)" />
                    <polyline
                      [attr.points]="chartPoints()"
                      fill="none"
                      stroke="#37d6c4"
                      stroke-width="3"
                      stroke-linejoin="round"
                      stroke-linecap="round"
                    />
                  }
                </svg>
              </div>
              <p class="small muted" style="margin: 8px 0 0">
                Le prix de référence est soit le prix barré du vendeur, soit son prix habituel :
                aucune remise n'est inventée à partir du marché.
              </p>
            </section>
          </div>

          <aside style="display: grid; gap: 18px">
            <section class="card panel">
              <div class="merchant-head">
                <div>
                  <h3 style="margin-bottom: 6px">Confiance vendeur</h3>
                  <div class="trust-number">
                    {{ d.trust.score | number: '1.0-1' }}<small>/100</small>
                  </div>
                </div>
                <span class="badge" [class]="'badge ' + trustClass(d.trust.level)">
                  {{ trustLabel(d.trust.level) }}
                </span>
              </div>

              <p class="small muted" style="margin: 8px 0 4px">
                Niveau de confiance sur les données disponibles :
                <strong>{{ d.trust.confidence | number: '1.0-0' }} %</strong>.
                Un score élevé ne signifie jamais « risque zéro ».
              </p>

              @if (d.trust.flags.length > 0) {
                <div class="flags" style="margin: 10px 0 6px">
                  @for (flag of d.trust.flags; track flag) {
                    <span class="flag">{{ flag }}</span>
                  }
                </div>
              }

              <div style="margin-top: 12px">
                @for (signal of d.trust.signals; track signal.label) {
                  <div class="signal">
                    <div class="signal-head">
                      <strong>{{ signal.label }}</strong>
                      <span class="small muted">
                        {{ signal.score * 100 | number: '1.0-0' }}/100 · poids {{ signal.weight }} %
                      </span>
                    </div>
                    <div class="signal-detail">{{ signal.detail }}</div>
                    <div class="bar" [class]="'bar ' + barClass(signal.score)">
                      <i [style.width.%]="signal.score * 100"></i>
                    </div>
                  </div>
                }
              </div>
            </section>

            <section class="card panel">
              <h3>Comment lire ce score ?</h3>
              <p class="small muted" style="margin: 0">
                Identité légale, ancienneté du domaine, réputation, moyens de paiement,
                politiques de retour et litiges sont pondérés. Les signaux manquants
                réduisent le niveau de confiance affiché.
              </p>
            </section>
          </aside>
        </div>
        }
      }
    </div>
  `,
})
export class DealDetailComponent {
  private readonly api = inject(ApiService);
  private readonly route = inject(ActivatedRoute);

  readonly detail = signal<DealDetail | null>(null);
  readonly loading = signal(true);
  readonly error = signal<string | null>(null);
  readonly commentText = signal('');
  readonly authorName = signal('');
  readonly commentBusy = signal(false);
  readonly commentError = signal<string | null>(null);
  readonly replyTo = signal<number | null>(null);
  readonly replyText = signal('');

  readonly chartMin = computed(() => {
    const history = this.detail()?.history ?? [];
    return history.length ? Math.min(...history.map((p) => p.price)) : 0;
  });

  readonly chartMax = computed(() => {
    const history = this.detail()?.history ?? [];
    return history.length ? Math.max(...history.map((p) => p.price)) : 0;
  });

  readonly median = computed(() => {
    const prices = (this.detail()?.history ?? []).map((p) => p.price).sort((a, b) => a - b);
    if (!prices.length) return 0;
    const mid = Math.floor(prices.length / 2);
    return prices.length % 2 === 0 ? (prices[mid - 1] + prices[mid]) / 2 : prices[mid];
  });

  readonly chartPoints = computed(() => this.toPoints());

  readonly areaPoints = computed(() => {
    const points = this.toPoints();
    if (!points) return '';
    return `10,180 ${points} 590,180`;
  });

  constructor() {
    const id = this.route.snapshot.paramMap.get('id');
    if (!id) {
      this.loading.set(false);
      this.error.set('Offre introuvable.');
      return;
    }

    this.api.getDeal(id).subscribe({
      next: (detail) => {
        this.detail.set(detail);
        this.loading.set(false);
      },
      error: () => {
        this.loading.set(false);
        this.error.set("Impossible de charger cette offre. Vérifiez que l'API tourne sur le port 8080.");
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

  promoLabel(deal: any): string {
    if (deal.promoType === 'CODE_PROMO') return '🏷️ Code promo';
    if (deal.promoType === 'PRIX_BARRE') return '✅ Prix barré vérifié';
    if (deal.promoType === 'BAISSE_PRIX') return '✅ Baisse de prix réelle';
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

  barClass(score: number): string {
    if (score >= 0.7) return '';
    if (score >= 0.4) return 'warn';
    return 'bad';
  }

  vote(value: number): void {
    const d = this.detail();
    if (!d) return;
    this.api.voteDeal(d.deal.offerId, value).subscribe({
      next: (social) => {
        const cur = this.detail();
        if (cur) this.detail.set({ ...cur, social });
      },
      error: () => {}
    });
  }

  rootComments(): any[] {
    return (this.detail()?.comments ?? []).filter((c: any) => !c.parentId);
  }

  repliesFor(commentId: number): any[] {
    return (this.detail()?.comments ?? []).filter((c: any) => c.parentId === commentId).slice().reverse();
  }

  submitComment(): void {
    const d = this.detail();
    const content = this.commentText().trim();
    if (!d || !content) return;
    this.commentBusy.set(true);
    this.commentError.set(null);
    this.api.addDealComment(d.deal.offerId, content, this.authorName().trim() || 'Utilisateur', null).subscribe({
      next: (comment) => {
        const comments = [comment, ...(this.detail()?.comments ?? [])];
        const social = d.social ? { ...d.social, commentsCount: (d.social.commentsCount ?? 0) + 1 } : d.social;
        this.detail.set({ ...this.detail()!, comments, social });
        this.commentText.set('');
        this.commentBusy.set(false);
      },
      error: () => {
        this.commentError.set("Impossible d'ajouter le commentaire.");
        this.commentBusy.set(false);
      }
    });
  }

  startReply(commentId: number): void {
    this.replyTo.set(this.replyTo() === commentId ? null : commentId);
    this.replyText.set('');
  }

  submitReply(parentId: number): void {
    const d = this.detail();
    const content = this.replyText().trim();
    if (!d || !content) return;
    this.commentBusy.set(true);
    this.api.addDealComment(d.deal.offerId, content, this.authorName().trim() || 'Utilisateur', parentId).subscribe({
      next: (comment) => {
        const comments = [comment, ...(this.detail()?.comments ?? [])];
        const social = d.social ? { ...d.social, commentsCount: (d.social.commentsCount ?? 0) + 1 } : d.social;
        this.detail.set({ ...this.detail()!, comments, social });
        this.replyText.set('');
        this.replyTo.set(null);
        this.commentBusy.set(false);
      },
      error: () => {
        this.commentError.set("Impossible d'ajouter la réponse.");
        this.commentBusy.set(false);
      }
    });
  }

  likeComment(commentId: number): void {
    const d = this.detail();
    if (!d) return;
    this.api.likeDealComment(d.deal.offerId, commentId).subscribe({
      next: (updated) => {
        const comments = (this.detail()?.comments ?? []).map((c: any) => c.id === updated.id ? { ...c, likes: updated.likes, likedByMe: updated.likedByMe } : c);
        this.detail.set({ ...this.detail()!, comments });
      }
    });
  }

  private toPoints(): string {
    const history = this.detail()?.history ?? [];
    if (history.length < 2) return '';

    const prices = history.map((p) => p.price);
    const min = Math.min(...prices);
    const max = Math.max(...prices);
    const range = max - min || 1;

    return history
      .map((point, index) => {
        const x = 10 + (index / (history.length - 1)) * 580;
        const y = 180 - ((point.price - min) / range) * 150;
        return `${x.toFixed(1)},${y.toFixed(1)}`;
      })
      .join(' ');
  }
}
