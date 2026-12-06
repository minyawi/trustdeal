# TrustDeal — Architecture technique

## 1. Vue d'ensemble

Monolithe modulaire Spring Boot 3.3.5 (Java 21) + SPA Angular 18. Le choix du monolithe est
délibéré pour le MVP : domaine unique, transactions simples, déploiement unique, frontières
de modules nettes permettant une extraction ultérieure.

```mermaid
flowchart TB
    subgraph Frontend [Angular 18 — standalone]
        UI[Composants signals]
        SVC[ApiService]
        UI --> SVC
    end

    subgraph Backend [Spring Boot 3.3]
        API[Controllers REST]
        DEAL[DealService]
        TRUST[TrustEngine]
        AGENT[AgentService]
        AI[AiAdvisor]
        SEED[DataSeeder]

        API --> DEAL
        API --> AGENT
        API --> TRUST
        DEAL --> TRUST
        DEAL --> AI
        AGENT --> DEAL
        AGENT --> AI
    end

    SVC -->|HTTP /api| API
    DEAL --> DB[(H2 en mémoire)]
    TRUST --> DB
    SEED --> DB
```

## 2. Modules backend

| Module | Responsabilité | Points clés |
|---|---|---|
| `domain` | Entités JPA | `Merchant`, `Product`, `Offer`, `PricePoint`, `UserInterest`, `Alert` |
| `repo` | Accès données | Spring Data, requêtes dérivées |
| `trust` | Score de confiance | Déterministe, 6 signaux, DTO explicable |
| `deals` | Offres et scoring | Médiane 90 j, remise, intérêts, détection de risque |
| `ingest` | Collecte | Connecteurs, normalisation, déduplication, relevés de prix, journal |
| `ai` | Agent et explications | Fallback local, client OpenAI-compatible optionnel |
| `api` | REST | Validation, DTO, codes HTTP |
| `config` | Configuration | CORS, seed de démonstration |

### Règles de dépendance

```
api → deals, ai, trust
deals → trust, ai, repo
ai → deals (DTO), trust
trust → domain
repo → domain
```

Aucun module métier ne dépend de `api`. Le moteur de confiance ne dépend d'aucun service
externe : il est testable en isolation.

### Pipeline de collecte

`ingest` est indépendant de `deals` : il produit des produits, marchands, offres et relevés
de prix. `DealService` les consomme ensuite.

```
OfferConnector.fetch()
  → RawOffer (DTO neutre)
  → validation (GTIN, prix > 0, URL HTTP, domaine)
  → upsert Product (clé GTIN)
  → upsert Merchant (clé domaine)
  → upsert Offer (clé produit + marchand)
  → PricePoint (1 par produit + marchand + jour)
  → IngestionRun (journal)
```

Une collecte concurrente est refusée (`AtomicBoolean`). Chaque source est journalisée avec
les compteurs lus/créés/mis à jour/ignorés. La collecte planifiée est désactivée par défaut
en démo (`trustdeal.ingestion.scheduled-enabled`). Voir `docs/ingestion.md`.

## 3. Modèle de données

```mermaid
erDiagram
    MERCHANT ||--o{ OFFER : propose
    PRODUCT ||--o{ OFFER : est_vendu
    PRODUCT ||--o{ PRICE_POINT : historise
    MERCHANT ||--o{ PRICE_POINT : releve
    OFFER ||--o{ ALERT : declenche
    USER_INTEREST }o--|| USER : appartient
```

- `Merchant` : identité, domaine, date de création, note, avis, moyens de paiement, retours,
  CGV, contact, blacklist, incidents.
- `Product` : GTIN, titre, marque, catégorie, description.
- `Offer` : prix, livraison, devise, URL, stock, code promo, date de relevé.
- `PricePoint` : produit, vendeur, prix, date (historique).
- `UserInterest` : utilisateur, type (`CATEGORY`, `BRAND`, `KEYWORD`), valeur, budget max.
- `Alert` : utilisateur, offre, motif, date, lu/non lu.

La colonne `value` de `UserInterest` est mappée en `interest_value` car `VALUE` est un mot
réservé H2/PostgreSQL.

## 4. Moteur de confiance

```mermaid
sequenceDiagram
    participant C as Client
    participant D as DealService
    participant T as TrustEngine
    participant R as Repositories

    C->>D: GET /api/deals
    D->>R: findAll offers + price points
    loop chaque offre
        D->>T: compute(merchant)
        T->>T: 6 signaux pondérés
        T-->>D: score, niveau, confiance, flags
        D->>D: remise vs médiane 90 j
        D->>D: score deal + détection suspecte
        D->>D: explication (AiAdvisor)
    end
    D-->>C: liste triée par score
```

### Pondérations

| Signal | Poids | Normalisation |
|---|---:|---|
| Identité légale | 20 | 1 si raison sociale + SIREN, sinon 0,05 |
| Ancienneté domaine | 15 | 60 mois = 1 ; 24 = 0,85 ; 12 = 0,7 ; 6 = 0,45 ; sinon 0,1 |
| Réputation | 25 | (note/5) × (0,5 + 0,5 × min(avis/500, 1)) |
| Paiement | 15 | carte + PayPal = 1 ; carte = 0,8 ; PayPal = 0,65 ; virement = 0,1 |
| Politiques | 15 | retours ≥ 14 j = 0,4 ; CGV +0,3 ; contact +0,3 |
| Litiges | 10 | 0 = 1 ; 1–2 = 0,7 ; 3–5 = 0,4 ; > 5 = 0,1 |

Score final = Σ(score_signal × poids) / 100, plafonné à 15 si blacklisté.

Niveau de **risque** : `FAIBLE` ≥ 80, `MOYEN` 60–79, `ÉLEVÉ` < 60.
**Confiance donnée** : couverture des champs critiques (identité, domaine, avis, CGV+contact).

### Score de bon plan

```
brut = 0,45 × min(remise/50, 1) + 0,35 × confiance/100 + 0,20 × intérêts
si suspect : brut ×= 0,30
score = min(1, brut) × 100
```

Suspect si :

- confiance < 55 **et** remise > 35 % ;
- virement uniquement **et** remise > 25 % ;
- vendeur blacklisté.

## 5. Agent

```mermaid
sequenceDiagram
    participant U as Utilisateur
    participant A as AgentService
    participant D as DealService
    participant AI as AiAdvisor

    U->>A: POST /api/agent/chat {message}
    A->>A: extraction budget (regex euros)
    A->>D: recommend(message, budget)
    D-->>A: offres scorées
    A->>AI: answer(question, offres)
    alt clé API présente
        AI->>AI: appel OpenAI-compatible
    else mode local
        AI->>AI: synthèse déterministe
    end
    AI-->>A: réponse française
    A-->>U: answer + deals + steps
```

L'agent expose ses étapes pour rester auditable. Le prompt système interdit de promettre
l'absence de risque et limite les recommandations aux niveaux `FAIBLE`/`MOYEN`.

## 6. Frontend

- Angular 18 **standalone**, composants lazy-loadés par route.
- État local via **signals** et `computed`.
- `ApiService` centralise les appels HTTP.
- `proxy.conf.json` redirige `/api` vers `localhost:8080` en développement.
- Courbe de prix en **SVG natif** (pas de dépendance de charting).
- Design responsive, thème sombre, badges de risque cohérents.

| Route | Écran |
|---|---|
| `/` | Liste filtrée + hero + statistiques |
| `/deals/:id` | Fiche, courbe 90 j, signaux détaillés |
| `/agent` | Chat, étapes, recommandations cliquables |
| `/merchants` | Classement de confiance des vendeurs |
| `/interests` | CRUD des intérêts |

## 7. Sécurité et honnêteté

- Aucun secret en dur : clé IA via variable d'environnement.
- CORS limité à `localhost:4200` en développement.
- Aucune donnée bancaire, aucun achat réel.
- Les scores sont présentés comme des indicateurs, avec niveau de confiance et limites.
- Les URL d'offres sont des domaines d'exemple (`*.example`).

## 8. Évolution

1. **PostgreSQL** + migrations Flyway ; index sur `(product_id, date)`.
2. **Authentification** JWT/OAuth2 et isolation des intérêts par utilisateur.
3. **Ingestion** : connecteurs marchands, normalisation GTIN, horodatage des relevés.
4. **Cache** des scores de confiance (calcul à la demande aujourd'hui).
5. **Observabilité** : Micrometer, traces, audit des décisions.
6. **Extraction** éventuelle de `trust` en service si plusieurs produits le consomment.
