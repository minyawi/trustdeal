import { CommonModule } from '@angular/common';
import { Component, inject, signal } from '@angular/core';
import { ApiService } from '../api.service';
import { MerchantTrust } from '../models';

@Component({
  selector: 'app-merchants',
  standalone: true,
  imports: [CommonModule],
  template: `
    <div class="container page">
      <div class="section-head">
        <div>
          <span class="eyebrow">Transparence</span>
          <h2>Confiance des vendeurs</h2>
          <p>
            Chaque score est la synthèse pondérée de signaux vérifiables. Un vendeur n'est
            jamais déclaré « sans risque » : le niveau de confiance indique la qualité des
            données disponibles.
          </p>
        </div>
      </div>

      @if (loading()) {
        <div class="empty">Calcul des scores de confiance…</div>
      } @else if (error()) {
        <div class="empty">{{ error() }}</div>
      } @else {
        <div class="merchant-grid">
          @for (merchant of merchants(); track merchant.id) {
            <section class="card panel">
              <div class="merchant-head">
                <div>
                  <h3>{{ merchant.name }}</h3>
                  <div class="domain">{{ merchant.domain }}</div>
                </div>
                <span class="badge" [class]="'badge ' + trustClass(merchant.trust.level)">
                  {{ trustLabel(merchant.trust.level) }}
                </span>
              </div>

              <p class="small muted" style="margin: 10px 0 12px">{{ merchant.description }}</p>

              <div style="display: flex; align-items: baseline; gap: 12px">
                <div class="trust-number">
                  {{ merchant.trust.score | number: '1.0-1' }}<small>/100</small>
                </div>
                <div class="small muted">
                  Confiance donnée<br />
                  <strong>{{ merchant.trust.confidence | number: '1.0-0' }} %</strong>
                </div>
              </div>

              @if (merchant.trust.flags.length > 0) {
                <div class="flags" style="margin: 10px 0 4px">
                  @for (flag of merchant.trust.flags; track flag) {
                    <span class="flag">{{ flag }}</span>
                  }
                </div>
              }

              <div style="margin-top: 8px">
                @for (signal of merchant.trust.signals; track signal.label) {
                  <div class="signal">
                    <div class="signal-head">
                      <strong>{{ signal.label }}</strong>
                      <span class="small muted">{{ signal.score * 100 | number: '1.0-0' }}/100</span>
                    </div>
                    <div class="signal-detail">{{ signal.detail }}</div>
                    <div class="bar" [class]="'bar ' + barClass(signal.score)">
                      <i [style.width.%]="signal.score * 100"></i>
                    </div>
                  </div>
                }
              </div>
            </section>
          }
        </div>
      }
    </div>
  `,
})
export class MerchantsComponent {
  private readonly api = inject(ApiService);

  readonly merchants = signal<MerchantTrust[]>([]);
  readonly loading = signal(true);
  readonly error = signal<string | null>(null);

  constructor() {
    this.api.getMerchants().subscribe({
      next: (merchants) => {
        this.merchants.set(merchants);
        this.loading.set(false);
      },
      error: () => {
        this.loading.set(false);
        this.error.set("Impossible de charger les vendeurs. Vérifiez que l'API tourne sur le port 8080.");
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

  barClass(score: number): string {
    if (score >= 0.7) return '';
    if (score >= 0.4) return 'warn';
    return 'bad';
  }
}
