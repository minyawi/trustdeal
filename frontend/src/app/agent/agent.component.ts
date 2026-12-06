import { CommonModule } from '@angular/common';
import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { ApiService } from '../api.service';
import { Deal } from '../models';

interface ChatMessage {
  role: 'user' | 'bot';
  text: string;
  deals?: Deal[];
  steps?: string[];
}

@Component({
  selector: 'app-agent',
  standalone: true,
  imports: [CommonModule, FormsModule, RouterLink],
  template: `
    <div class="container page">
      <div class="section-head">
        <div>
          <span class="eyebrow">Agent d'achat</span>
          <h2>Votre négociateur de bons plans</h2>
          <p>
            Décrivez votre besoin et votre budget. L'agent cherche les offres, vérifie la
            confiance des vendeurs, calcule le prix médian et explique sa recommandation.
          </p>
        </div>
      </div>

      <div class="chat-shell">
        <section class="card chat-window">
          <div class="chat-log">
            <div class="msg bot">
              Bonjour 👋 Je suis l'agent TrustDeal. Dites-moi ce que vous cherchez et votre
              budget : je vais comparer les offres et signaler les vendeurs à risque.
            </div>

            @for (message of messages(); track $index) {
              <div class="msg" [class]="'msg ' + message.role">
                {{ message.text }}

                @if (message.steps?.length) {
                  <div style="margin-top: 10px">
                    <div class="small muted" style="margin-bottom: 6px">Étapes de l'agent</div>
                    <ul class="steps">
                      @for (step of message.steps; track step) {
                        <li>{{ step }}</li>
                      }
                    </ul>
                  </div>
                }

                @for (deal of message.deals ?? []; track deal.offerId) {
                  <a class="mini-deal" style="display: block" [routerLink]="['/deals', deal.offerId]">
                    <strong>{{ deal.title }}</strong> — {{ deal.price | number: '1.2-2' }} €
                    chez {{ deal.merchantName }}
                    <div class="small muted" style="margin-top: 2px">
                      Confiance {{ deal.trustLevel | lowercase }} ({{ deal.trustScore | number: '1.0-0' }}/100)
                      · score deal {{ deal.dealScore | number: '1.0-1' }}/100
                      @if (deal.suspicious) {
                        · <span style="color: var(--bad)">⚠️ offre à risque</span>
                      }
                    </div>
                  </a>
                }
              </div>
            }

            @if (sending()) {
              <div class="msg bot">Recherche, vérification des vendeurs et calcul des scores…</div>
            }
          </div>

          <div class="suggestions">
            @for (suggestion of suggestions; track suggestion) {
              <button class="suggestion" type="button" (click)="useSuggestion(suggestion)">
                {{ suggestion }}
              </button>
            }
          </div>

          <div class="chat-input">
            <input
              class="input"
              placeholder="Ex. un casque Sony sous 400 €…"
              [ngModel]="draft()"
              (ngModelChange)="draft.set($event)"
              (keyup.enter)="send()"
              [disabled]="sending()"
            />
            <button class="btn" type="button" (click)="send()" [disabled]="sending() || !draft().trim()">
              Envoyer
            </button>
          </div>
        </section>

        <aside class="card panel">
          <h3>Ce que fait l'agent</h3>
          <ul class="steps">
            <li>Détecte le budget et la catégorie dans votre phrase</li>
            <li>Compare chaque prix au prix médian des 90 derniers jours</li>
            <li>Vérifie l'identité, la réputation et les politiques du vendeur</li>
            <li>Pénalise fortement les offres incohérentes ou à paiement risqué</li>
            <li>Explique la recommandation, sans promettre un risque zéro</li>
          </ul>

          <div class="notice" style="margin-top: 16px">
            Mode démo : l'explication est générée localement. Si une clé
            <code>OPENAI_API_KEY</code> est configurée côté serveur, l'agent peut utiliser
            un modèle compatible OpenAI.
          </div>

          <p class="small muted" style="margin: 14px 0 0">
            L'agent ne réalise aucun achat et ne demande jamais vos identifiants bancaires.
          </p>
        </aside>
      </div>
    </div>
  `,
})
export class AgentComponent {
  private readonly api = inject(ApiService);

  readonly suggestions = [
    'Un casque high-tech sous 400 €',
    'Une machine à café pas chère',
    'Une console de jeu sous 500 €',
    'Un tapis de yoga sous 50 €',
  ];

  readonly messages = signal<ChatMessage[]>([
    {
      role: 'bot',
      text:
        "Posez votre question en français. Je vais chercher les offres, vérifier la confiance " +
        "des vendeurs et vous expliquer mon choix.",
    },
  ]);
  readonly draft = signal('');
  readonly sending = signal(false);

  useSuggestion(suggestion: string): void {
    this.draft.set(suggestion);
    this.send();
  }

  send(): void {
    const message = this.draft().trim();
    if (!message || this.sending()) return;

    this.messages.set([...this.messages(), { role: 'user', text: message }]);
    this.draft.set('');
    this.sending.set(true);

    this.api.ask(message).subscribe({
      next: (response) => {
        this.messages.set([
          ...this.messages(),
          {
            role: 'bot',
            text: response.answer,
            deals: response.deals,
            steps: response.steps,
          },
        ]);
        this.sending.set(false);
      },
      error: () => {
        this.messages.set([
          ...this.messages(),
          {
            role: 'bot',
            text:
              "Je n'arrive pas à joindre le moteur de recommandation. " +
              "Vérifiez que l'API Spring Boot tourne sur le port 8080.",
          },
        ]);
        this.sending.set(false);
      },
    });
  }
}
