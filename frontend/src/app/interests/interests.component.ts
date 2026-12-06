import { CommonModule } from '@angular/common';
import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ApiService } from '../api.service';
import { Interest } from '../models';

@Component({
  selector: 'app-interests',
  standalone: true,
  imports: [CommonModule, FormsModule],
  template: `
    <div class="container page">
      <div class="section-head">
        <div>
          <span class="eyebrow">Personnalisation</span>
          <h2>Mes intérêts</h2>
          <p>
            TrustDeal pondère les offres qui correspondent à vos catégories, marques et
            mots-clés. Vous gardez le contrôle : ajoutez ou supprimez chaque intérêt.
          </p>
        </div>
      </div>

      <div class="two-col">
        <section class="card panel">
          <h3>Intérêts actifs ({{ interests().length }})</h3>

          @if (loading()) {
            <div class="empty">Chargement…</div>
          } @else if (interests().length === 0) {
            <div class="empty">Aucun intérêt : ajoutez-en un pour personnaliser le classement.</div>
          } @else {
            @for (interest of interests(); track interest.id) {
              <div class="interest-row">
                <div>
                  <div class="interest-type">{{ typeLabel(interest.type) }}</div>
                  <strong>{{ interest.value }}</strong>
                  @if (interest.maxPrice != null) {
                    <div class="small muted">Budget max {{ interest.maxPrice | number: '1.0-2' }} €</div>
                  }
                </div>
                <button
                  class="btn btn-danger"
                  type="button"
                  (click)="remove(interest)"
                  [disabled]="busy()"
                >
                  Supprimer
                </button>
              </div>
            }
          }
        </section>

        <section class="card panel">
          <h3>Ajouter un intérêt</h3>
          <form class="form-stack" (ngSubmit)="add()">
            <div class="field">
              <label for="type">Type</label>
              <select
                id="type"
                class="select"
                [ngModel]="type()"
                (ngModelChange)="type.set($event)"
                name="type"
              >
                <option value="CATEGORY">Catégorie</option>
                <option value="BRAND">Marque</option>
                <option value="KEYWORD">Mot-clé</option>
              </select>
            </div>

            <div class="field">
              <label for="value">Valeur</label>
              <input
                id="value"
                class="input"
                name="value"
                placeholder="Ex. High-Tech, Sony, café…"
                [ngModel]="value()"
                (ngModelChange)="value.set($event)"
              />
            </div>

            <div class="field">
              <label for="budget">Budget max indicatif (€, optionnel)</label>
              <input
                id="budget"
                class="input"
                name="budget"
                type="number"
                min="0"
                placeholder="500"
                [ngModel]="maxPrice()"
                (ngModelChange)="maxPrice.set($event)"
              />
            </div>

            @if (error()) {
              <div class="notice danger">{{ error() }}</div>
            }

            <button class="btn" type="submit" [disabled]="busy()">
              {{ busy() ? 'Ajout…' : 'Ajouter cet intérêt' }}
            </button>
          </form>

          <p class="small muted" style="margin: 14px 0 0">
            Les intérêts servent uniquement au classement local de la démo. Aucune donnée
            n'est envoyée à un tiers.
          </p>
        </section>
      </div>
    </div>
  `,
})
export class InterestsComponent {
  private readonly api = inject(ApiService);

  readonly interests = signal<Interest[]>([]);
  readonly loading = signal(true);
  readonly busy = signal(false);
  readonly error = signal<string | null>(null);

  readonly type = signal('CATEGORY');
  readonly value = signal('');
  readonly maxPrice = signal<number | null>(null);

  constructor() {
    this.load();
  }

  load(): void {
    this.api.getInterests().subscribe({
      next: (interests) => {
        this.interests.set(interests);
        this.loading.set(false);
      },
      error: () => {
        this.loading.set(false);
        this.error.set("Impossible de charger les intérêts. Vérifiez que l'API tourne sur le port 8080.");
      },
    });
  }

  add(): void {
    if (!this.value().trim()) {
      this.error.set('Saisissez une valeur (catégorie, marque ou mot-clé).');
      return;
    }

    this.busy.set(true);
    this.error.set(null);

    this.api.addInterest(this.type(), this.value().trim(), this.maxPrice()).subscribe({
      next: (interest) => {
        this.interests.set([...this.interests(), interest]);
        this.value.set('');
        this.maxPrice.set(null);
        this.busy.set(false);
      },
      error: () => {
        this.busy.set(false);
        this.error.set("L'ajout a échoué. Réessayez.");
      },
    });
  }

  remove(interest: Interest): void {
    this.busy.set(true);
    this.api.deleteInterest(interest.id).subscribe({
      next: () => {
        this.interests.set(this.interests().filter((i) => i.id !== interest.id));
        this.busy.set(false);
      },
      error: () => {
        this.busy.set(false);
        this.error.set('La suppression a échoué. Réessayez.');
      },
    });
  }

  typeLabel(type: string): string {
    if (type === 'CATEGORY') return 'Catégorie';
    if (type === 'BRAND') return 'Marque';
    return 'Mot-clé';
  }
}
