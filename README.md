# TrustDeal

**Les bons plans, sans les pièges.**

TrustDeal est un chasseur de bons plans qui ne se contente pas de comparer des prix : il
vérifie la confiance du vendeur, détecte les fausses promotions et explique chaque
recommandation. Le projet est un MVP fonctionnel : backend Spring Boot 3, frontend
Angular 18, moteur de confiance explicable, agent d'achat et données de démonstration.

> ⚠️ TrustDeal n'affirme jamais qu'un vendeur est « sans risque ». Il affiche un niveau de
> risque (`FAIBLE`, `MOYEN`, `ÉLEVÉ`) et un niveau de confiance sur les données disponibles.

---

## 1. Ce que fait l'application

| Fonctionnalité | Description |
|---|---|
| **Bons plans classés** | Score combinant remise réelle vs médiane 90 jours, confiance vendeur et intérêts utilisateur. |
| **Confiance explicable** | 6 signaux pondérés : identité légale, ancienneté du domaine, réputation, paiement, politiques, litiges. |
| **Détection d'offres suspectes** | Remise anormale + vendeur faible + virement uniquement ⇒ forte pénalité et alerte visuelle. |
| **Historique de prix** | Courbe des relevés 90 jours, médiane, min/max ; le prix barré du vendeur n'est jamais utilisé comme référence. |
| **Intérêts personnalisables** | Catégories, marques, mots-clés ; ajout/suppression via l'API et l'UI. |
| **Agent d'achat** | Comprend une demande en français, extrait le budget, cherche, vérifie, classe et explique. |
| **Alertes** | Fil d'alertes avec motif et niveau de risque. |
| **Collecte multi-sources** | Connecteurs extensibles (démo JSON + flux affilié CSV/XML + Shopify gratuit), normalisation GTIN, déduplication, relevés de prix et journal d'ingestion. |
| **Mode IA locale par défaut** | Aucune clé requise ; possibilité de brancher une API compatible OpenAI. |
| **Plafonds IA** | Quota quotidien par utilisateur, budget mensuel, tokens de sortie limités, bascule locale gratuite. |

---

## 2. Architecture

```mermaid
flowchart LR
    A[Angular 18<br/>SPA standalone] -->|/api| B[Spring Boot 3.3<br/>REST]
    B --> C[DealService<br/>scoring & médiane]
    B --> D[TrustEngine<br/>6 signaux pondérés]
    B --> E[AgentService<br/>budget + recommandation]
    E --> F[AiAdvisor<br/>local ou OpenAI-compatible]
    C --> D
    C --> G[(H2<br/>démo)]
    D --> G
```

```
trustdeal/
├── backend/          Spring Boot 3.3.5 · Java 21 · JPA · H2 · Lombok
│   └── src/main/java/com/trustdeal/
│       ├── domain/   Merchant, Product, Offer, PricePoint, UserInterest, Alert
│       ├── repo/     Spring Data repositories
│       ├── trust/    TrustEngine + DTO explicables
│       ├── deals/    DealService, scoring, historique
│       ├── ingest/   connecteurs, normalisation, déduplication
│       ├── ai/       AiAdvisor, AgentService
│       ├── api/      Controllers REST
│       └── config/   DataSeeder, CORS
├── frontend/         Angular 18 standalone · signals · proxy /api
│   └── src/app/
│       ├── deals/    liste + fiche avec courbe de prix
│       ├── trust/    page confiance vendeurs
│       ├── interests/ gestion des intérêts
│       └── agent/    chat avec étapes et recommandations
├── docs/             PRD + architecture
└── docker-compose.yml
```

---

## 3. Le moteur de confiance

Chaque vendeur reçoit un score sur 100, calculé à partir de signaux vérifiables :

| Signal | Poids | Exemples de données |
|---|---:|---|
| Identité légale | 20 % | Raison sociale + SIREN renseignés |
| Ancienneté du domaine | 15 % | Date de création du domaine |
| Réputation | 25 % | Note /5 et volume d'avis |
| Paiement et remboursement | 15 % | Carte, PayPal, virement uniquement |
| Politiques de vente | 15 % | Délai de retour, CGV, page contact |
| Litiges et incidents | 10 % | Nombre d'incidents, blacklist |

- **Niveau de risque** : `FAIBLE` ≥ 80, `MOYEN` 60–79, `ÉLEVÉ` < 60.
- **Confiance dans la donnée** : % de champs critiques renseignés. Un score élevé avec
  une confiance de 50 % doit être lu avec prudence.
- Un vendeur blacklisté est plafonné à 15/100.
- Chaque signal expose son libellé, sa valeur, son poids et un détail lisible : l'utilisateur
  peut contester ou comprendre le résultat.

### Score d'un bon plan

```
score = 0.45 × min(remise / 50 %, 1)
      + 0.35 × (score_confiance / 100)
      + 0.20 × correspondance_intérêts
```

Si l'offre est jugée suspecte (confiance < 55 et remise > 35 %, ou virement uniquement avec
remise > 25 %, ou vendeur blacklisté), le score est multiplié par **0,30**. Une remise
supérieure à 60 % ajoute un signal « Prix anormalement bas ».

La remise est calculée par rapport à la **médiane des relevés de prix des 90 derniers
jours**, jamais par rapport au prix barré affiché par le marchand.

---

## 4. Démarrage rapide

### Prérequis

- Java 21
- Maven 3.9+
- Node.js 22+ et npm 10+

Sur cette machine, un JDK et Maven locaux sont installés dans `~/tools` :

```bash
export JAVA_HOME=/home/minyaouiami/tools/jdk21
export PATH=$JAVA_HOME/bin:/home/minyaouiami/tools/maven/bin:$PATH
```

### Backend

```bash
cd trustdeal/backend
mvn spring-boot:run
# API : http://localhost:8080
# H2  : http://localhost:8080/h2-console (JDBC jdbc:h2:mem:trustdeal, user sa)
```

### Frontend

```bash
cd trustdeal/frontend
npm install
npm start
# UI : http://localhost:4200
```

Le proxy Angular redirige `/api` vers `http://localhost:8080` (`proxy.conf.json`).

> **Note WSL** : si `npm` pointe vers une installation Windows, utilisez un npm Linux
> (`corepack npm@10.9.2 install`, puis `corepack npm@10.9.2 start`) pour éviter les erreurs
> de binaires natifs (esbuild).

### Tests

```bash
cd trustdeal/backend
mvn test
```

24 tests couvrent le moteur de confiance, les principaux endpoints (offres, fiche, agent,
vendeurs, plafonds IA), l'idempotence de l'ingestion, le connecteur Shopify et le
connecteur affilié CSV/XML.

---

## 5. API

| Méthode | Endpoint | Description |
|---|---|---|
| `GET` | `/api/deals?q=&category=&maxPrice=&minTrust=` | Offres classées par score |
| `GET` | `/api/deals/{id}` | Fiche + historique de prix + signaux de confiance |
| `GET` | `/api/merchants` | Vendeurs triés par confiance |
| `GET` | `/api/interests` | Intérêts de l'utilisateur `demo` |
| `POST` | `/api/interests` | Ajouter `{ "type": "BRAND", "value": "Sony", "maxPrice": 500 }` |
| `DELETE` | `/api/interests/{id}` | Supprimer un intérêt |
| `GET` | `/api/alerts` | Alertes de l'utilisateur `demo` |
| `POST` | `/api/agent/chat` | `{ "message": "un casque sous 400 €" }` |
| `POST` | `/api/ingestion/run` | Déclenche la collecte de toutes les sources |
| `GET` | `/api/ingestion/runs` | Journal des 20 dernières collectes |
| `GET` | `/api/ingestion/sources` | Sources actives (ex. `affiliate`, `demo-affiliate`, `shopify`) |
| `GET` | `/api/ai/usage?userId=demo` | Consommation IA, quota et budget restant |

Exemple :

```bash
curl -s "http://localhost:8080/api/deals?category=High-Tech&maxPrice=500" | jq
curl -s -X POST http://localhost:8080/api/agent/chat \
  -H 'Content-Type: application/json' \
  -d '{"message":"Je cherche un casque Sony sous 400 euros"}'
```

### Activer un modèle distant (optionnel)

```bash
export OPENAI_API_KEY=sk-...
export OPENAI_MODEL=gpt-4o-mini
# éventuellement OPENAI_BASE_URL pour un endpoint compatible
```

Sans clé, l'agent utilise une explication locale déterministe : la démo fonctionne hors ligne.

Des plafonds sont appliqués avant chaque appel payant : quota quotidien par utilisateur,
budget mensuel global, tokens de sortie limités. En cas de dépassement, l'agent bascule
automatiquement en réponse locale gratuite. Consultez `GET /api/ai/usage?userId=demo`.

```yaml
trustdeal:
  ai:
    max-output-tokens: 300
    daily-requests-per-user: 20
    monthly-budget-usd: 5.0
```

---

## 6. Collecte des offres

Le MVP embarque un pipeline d'ingestion complet avec un connecteur de démonstration qui
simule un flux affilié JSON.

- `OfferConnector` : contrat `sourceId()` + `fetch()` ; une source = une classe.
- `DemoAffiliateFeedConnector` : lit `backend/src/main/resources/feeds/demo-affiliate.json`.
- `OfferIngestionService` : validation, normalisation GTIN, upsert produit/marchand/offre,
  un relevé de prix par jour.
- `IngestionOrchestrator` : verrou anti-concurrence, exécution planifiée optionnelle,
  journal des exécutions.
- `POST /api/ingestion/run` : collecte manuelle, aussi déclenchable par le bouton
  **« Synchroniser les flux »** de l'UI.

Le flux de démo contient 4 lignes : 2 offres créées, 1 mise à jour, 1 ligne invalide
ignorée. Relancer la collecte ne duplique ni les offres ni les relevés du jour.

### Première source gratuite : Shopify

Le connecteur `shopify` interroge l'endpoint public `/products.json` de boutiques
configurées, sans clé API. Activez-le dans `application.yml` :

```yaml
trustdeal:
  ingestion:
    demo-feed-enabled: false   # en production
  sources:
    shopify:
      enabled: true
      stores:
        - domain: ma-boutique.myshopify.com
          name: Ma Boutique
          country: FR
          # métadonnées optionnelles : legalName, siren, rating, reviewCount…
```

```bash
curl -X POST http://localhost:8080/api/ingestion/run
curl http://localhost:8080/api/ingestion/sources
```

Limites : chaque boutique doit être ajoutée, certaines bloquent `/products.json`, et sans
métadonnées vendeur la confiance reste faible. L'historique de prix se construit jour après
jour ; le `compare_at_price` n'est jamais utilisé comme preuve de remise.

### La source qui couvre « partout » : flux affilié CSV/XML

Un réseau affilié (Awin, Effiliation, Kwanko, CJ, Rakuten) donne accès à des centaines de
marchands avec **un seul flux**. Le connecteur `affiliate` lit un ou plusieurs flux CSV ou
XML et applique un **mapping configurable** : chaque réseau nomme ses colonnes différemment.

```yaml
trustdeal:
  ingestion:
    demo-feed-enabled: false
  sources:
    affiliate:
      enabled: true
      feeds:
        - id: awin-fr
          format: CSV
          location: https://productdata.awin.com/datafeed/download/apikey/VOTRE_CLE/...
          delimiter: ";"
          has-header: true
          currency: EUR
          mapping:
            gtin: ean
            title: product_name
            brand: brand_name
            price: search_price
            shipping: delivery_cost
            url: aw_deep_link
            inStock: in_stock
            merchantName: merchant_name
            merchantDomain: merchant_domain
```

```bash
curl -X POST http://localhost:8080/api/ingestion/run
curl http://localhost:8080/api/ingestion/sources   # ["affiliate"]
```

Le mapping couvre aussi le vendeur (raison sociale, SIREN, note, retours, incidents) et
accepte les formats de prix européens (`12,90`, `1.234,56 €`). Un flux XML utilise
`format: XML`, `record-tag: product` et des chemins imbriqués (`merchant/domain`).

Limites : un mapping par flux, mise à jour 1 à 4 fois par jour, données vendeur souvent
incomplètes, pas de conversion de devise. N'utilisez que des flux autorisés et respectez
les CGU du réseau. Détail complet : [`docs/ingestion.md`](docs/ingestion.md).

### L'IA cherche-t-elle toute seule ?

**Non.** L'IA de TrustDeal ne navigue pas sur le web et n'appelle aucune API marchande.
Elle a **besoin des sources** :

1. les connecteurs collectent les offres (affilié, Shopify, eBay, APIs marchandes) ;
2. `OfferIngestionService` valide, normalise et stocke ;
3. `DealService` et `TrustEngine` filtrent, scorent et vérifient ;
4. `AiAdvisor` reformule et explique **uniquement les offres déjà en base**.

Sans source, la base est vide et l'IA ne peut rien recommander. Sans clé API, elle
fonctionne en mode local gratuit. Avec une clé, le LLM reçoit seulement la question et
les 5 meilleures offres : il ne peut ni inventer un prix, ni lancer une recherche.

Pour rendre l'IA autonome, il faudrait ajouter du **tool calling** + une **API de
recherche externe** + des garde-fous (allowlist, quotas, citations, revérification des
prix). Ce n'est pas activé aujourd'hui. Explication complète :
[`docs/ai-et-sources.md`](docs/ai-et-sources.md).

Stratégie cible détaillée dans [`docs/ingestion.md`](docs/ingestion.md) : flux affiliés et
APIs marchandes d'abord, communautés comme signal, scraping en dernier recours.

---

## 7. Données de démonstration

6 vendeurs, 12 produits, 14 offres, 12 relevés de prix par produit, 4 intérêts et 3 alertes.

Cas d'usage prévus :

- **TechNova** : vendeur sérieux, confiance ~98/100.
- **ElectroPasCher** : domaine récent, pas d'entité légale, virement uniquement, 12 litiges
  ⇒ confiance ~13/100, offres fortement pénalisées.
- **SportElite** : confiance moyenne, retours courts.
- Offres cohérentes (café, TV, livres) et offres « trop belles » (MacBook à 699 €) pour
  illustrer la détection de faux bons plans.

---

## 8. Limites assumées

- Données **simulées** : aucun scraping réel, aucun paiement, aucune vérification SIREN live.
- Le score de confiance est un **indicateur**, pas une garantie juridique.
- L'agent ne réalise pas d'achat et ne demande jamais d'identifiants bancaires.
- H2 en mémoire : les données sont réinitialisées à chaque redémarrage.
- Pas encore d'authentification : l'utilisateur de démo est `demo`.

## 9. Prochaines étapes

1. **Trust receipt** : reçu horodaté et signé des vérifications effectuées sur une offre.
2. **Agent négociateur** : génération de messages de négociation et suivi des réponses.
3. **Achat conditionnel** : achat automatique si prix cible + seuil de confiance atteints.
4. **Détecteur d'obsolescence** : signaler qu'un produit va être remplacé avant d'acheter.
5. **Coût réel total** : livraison, garantie, consommables, abonnement, revente estimée.
6. **Agent red-team** : simuler les techniques d'arnaque pour éduquer l'utilisateur.
7. **Achats groupés** : négociation collective animée par un agent.
8. **Sécurité** : authentification, rate limiting, audit des décisions du moteur.

---

## 10. Stack et choix techniques

- **Spring Boot 3.3.5 / Java 21** : mûr, typé, testable, adapté à un monolithe modulaire.
- **Angular 18 standalone + signals** : état local simple, composants lazy-loadés, build
  compact (~293 kB initial).
- **H2** : zéro infrastructure pour la démo ; migration PostgreSQL triviale via JPA.
- **TrustEngine déterministe** : auditable, testable, sans boîte noire ; l'IA générative
  intervient seulement pour l'explication et la conversation.
- **Fallback local** : l'application reste utilisable sans clé API ni réseau.

---

## 11. Passage en production

Le guide complet est dans [`docs/production.md`](docs/production.md) : checklist
infrastructure, sécurité, coûts des sources de deals, coût de l'IA et plafonds.

Points clés :

- **Données** : pas d'API gratuite universelle. Flux affiliés et APIs marchandes d'abord,
  communautés comme signal, scraping en dernier recours.
- **IA** : mode local gratuit par défaut ; mode distant plafonné (quota quotidien, budget
  mensuel, tokens) avec bascule locale automatique.
- **Avant go-live** : PostgreSQL + Flyway, authentification réelle, HTTPS, rate limiting,
  secrets, sauvegardes, observabilité et pages légales.
