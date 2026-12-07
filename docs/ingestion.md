# Collecte des offres — stratégie et implémentation

## 1. Principe

Collecter des offres ne consiste pas à « scraper des sites ». Un pipeline fiable enchaîne :

1. **acquérir** des données autorisées (flux, API, partenariats) ;
2. **normaliser** les formats et identifiants ;
3. **dédupliquer** produits et offres ;
4. **historiser** les prix pour calculer une vraie référence ;
5. **contrôler la qualité** et journaliser chaque exécution.

TrustDeal implémente déjà ce pipeline avec un connecteur de démonstration. Les connecteurs
réels se branchent derrière le même contrat.

---

## 2. Les familles de sources

### A. Flux affiliés (le socle)

Réseaux : Awin, CJ Affiliate, Rakuten Advertising, Effiliation, Kwanko, Tradedoubler,
Amazon Associates / PA-API, eBay Partner Network.

| Avantages | Limites |
|---|---|
| Large couverture marchande | Formats hétérogènes (XML, CSV, JSON) |
| Prix, stock, URL, GTIN souvent fournis | Mise à jour quotidienne, parfois horaire |
| Cadre contractuel clair | Commission et attribution à gérer |
| Un seul connecteur = des centaines de marchands | Données parfois incomplètes ou obsolètes |

C'est la **première source à intégrer** : légal, structuré, scalable.

### B. APIs marchandes directes

Shopify (`/products.json`), WooCommerce REST, PrestaShop Webservice, Magento, APIs maison.

| Avantages | Limites |
|---|---|
| Données temps réel (prix, stock) | Nécessite un accord par marchand |
| Identifiants produits propres | Couverture limitée au portefeuille signé |
| Pas de parsing fragile | Authentification et quotas à gérer |

C'est la source **la plus fiable** pour les marchands partenaires.

### C. Flux retailers / comparateurs

Google Merchant Center, Idealo, flux Fnac/Darty via affiliation.

| Avantages | Limites |
|---|---|
| Catalogue très large | Conditions d'usage strictes |
| GTIN et catégories normalisés | Données parfois agrégées et retardées |
| Bon pour la couverture | Peu de contrôle sur la fraîcheur |

### D. Communautés de bons plans

Dealabs, HotUKDeals, Slickdeals, Reddit.

| Avantages | Limites |
|---|---|
| Détection précoce des promos | Ce n'est pas une source de vérité prix |
| Signal communautaire utile | API/RSS limités, ToS à respecter |
| Contexte et votes | Risque de doublons et d'affiliation cachée |

À utiliser comme **signal de découverte**, puis vérifier l'offre à la source (marchand ou
flux affilié). Ne jamais recopier un prix communautaire sans vérification.

### E. Scraping — dernier recours

Le scraping est fragile juridiquement et techniquement :

- conditions d'utilisation et `robots.txt` à respecter ;
- anti-bot, captchas, changements de DOM ;
- charge serveur et réputation ;
- données personnelles à ne pas collecter.

Règles minimales si vous y avez recours : pages publiques uniquement, rate limiting, cache,
user-agent identifiable, aucun contournement de protection, veille juridique. **Préférez
toujours une API ou un flux.**

### F. Données de confiance vendeur

La collecte ne s'arrête pas aux prix :

| Donnée | Source possible |
|---|---|
| Identité légale (SIREN/SIRET) | API INSEE Sirene, INPI, annuaire-entreprises.data.gouv.fr |
| Ancienneté du domaine | WHOIS/RDAP |
| Avis | APIs Trustpilot, Google Places, avis internes |
| Litiges | signalements internes, DGCCRF, associations de consommateurs |
| Paiement / retours / CGV | page marchand, contrat d'affiliation, vérification manuelle |

Ces données alimentent le `TrustEngine`. Elles doivent être **horodatées** et leur source
affichée.

---

## 2.1 Démarrer gratuitement avec Shopify

Shopify expose un endpoint public `/products.json` sur de nombreuses boutiques. C'est la
première source gratuite branchée dans TrustDeal : pas de clé API, pas de compte, mais un
accord par boutique et le respect de leurs conditions.

### Ce que le connecteur récupère

- titre, variante, marque (`vendor`), type de produit ;
- prix, disponibilité, SKU, code-barres (GTIN) ;
- URL produit avec la variante ;
- description HTML nettoyée ;
- métadonnées vendeur optionnelles (raison sociale, SIREN, note, retours…).

### Activation

Dans `application.yml` (ou un profil `application-prod.yml`) :

```yaml
trustdeal:
  ingestion:
    # Désactiver le flux de démonstration en production
    demo-feed-enabled: false
  sources:
    shopify:
      enabled: true
      currency: EUR
      max-pages: 2
      page-size: 250
      stores:
        - domain: ma-boutique.myshopify.com
          name: Ma Boutique
          country: FR
          legalName: Ma Boutique SAS
          siren: "12345678900012"
          domainCreatedAt: 2020-01-15
          rating: 4.4
          reviewCount: 320
          acceptsCard: true
          acceptsPaypal: true
          returnDays: 30
          hasCgv: true
          hasContactPage: true
          incidents: 0
```

Puis :

```bash
curl -X POST http://localhost:8080/api/ingestion/run
curl http://localhost:8080/api/ingestion/sources
```

La boutique apparaît dans les offres, avec un relevé de prix du jour.

### Limites à connaître

- **Ce n'est pas un catalogue global** : chaque boutique doit être ajoutée.
- Certaines boutiques **désactivent** `/products.json` ou renvoient `403`/`429`. Le
  connecteur journalise l'échec et continue avec les autres.
- Sans métadonnées vendeur, le score de confiance reste **faible** (identité, avis et
  ancienneté inconnus). C'est volontaire : la confiance affichée doit refléter la donnée
  disponible.
- Pas d'historique de prix au départ : la remise et le score de deal se construisent au fil
  des relevés quotidiens. On n'utilise **jamais** le `compare_at_price` comme preuve de
  remise.
- Les prix sont en devise configurée ; pas de conversion automatique dans le MVP.

### Légal

- N'ajoutez que des boutiques dont vous avez lu les conditions d'utilisation.
- Identifiez-vous avec un user-agent clair, limitez la fréquence, cachez les résultats.
- Ne contournez ni les limitations ni les protections.
- Pour un volume important, préférez un flux affilié ou un accord marchand.

### Ensuite

Une fois Shopify validé, ajoutez :

1. un réseau affilié (Awin/Effiliation) pour la couverture ;
2. les APIs marchandes de vos partenaires ;
3. l'enrichissement SIREN/WHOIS pour remonter la confiance des nouveaux vendeurs.

---

## 2.2 Flux affilié CSV/XML — le connecteur générique

C'est **la brique qui répond à l'objectif « récupérer les deals partout »**. Un réseau
affilié (Awin, Effiliation, Kwanko, CJ, Rakuten…) donne accès à des centaines ou des
milliers de marchands avec **un seul flux**. Le connecteur `affiliate` lit ce flux, quel
que soit son format, grâce à un mapping configurable.

### Pourquoi un mapping ?

Chaque réseau nomme ses colonnes différemment : `ean`, `gtin`, `product_name`, `name`,
`search_price`, `price`, `aw_deep_link`, `url`… Plutôt que de coder un parseur par
réseau, TrustDeal mappe les champs normalisés vers les colonnes du flux.

### Activation

```yaml
trustdeal:
  ingestion:
    demo-feed-enabled: false       # en production
  sources:
    affiliate:
      enabled: true
      feeds:
        - id: awin-fr
          format: CSV
          location: https://productdata.awin.com/datafeed/download/apikey/VOTRE_CLE/fid/12345/language/fr/columns/...
          charset: UTF-8
          delimiter: ";"
          has-header: true
          currency: EUR
          mapping:
            externalId: aw_product_id
            gtin: ean
            title: product_name
            brand: brand_name
            category: merchant_category
            description: description
            price: search_price
            shipping: delivery_cost
            currency: currency
            url: aw_deep_link
            inStock: in_stock
            couponCode: voucher_code
            merchantName: merchant_name
            merchantDomain: merchant_domain
            merchantCountry: country
          merchant:
            country: FR
```

Puis :

```bash
curl -X POST http://localhost:8080/api/ingestion/run
curl http://localhost:8080/api/ingestion/sources   # ["affiliate"]
curl http://localhost:8080/api/ingestion/runs
```

### Format XML

```yaml
trustdeal:
  sources:
    affiliate:
      enabled: true
      feeds:
        - id: partenaire-xml
          format: XML
          location: https://partenaire.example/feed.xml
          record-tag: product          # balise d'une ligne
          currency: EUR
          mapping:
            gtin: gtin
            title: name
            brand: brand
            price: price
            shipping: shipping
            url: url
            inStock: availability
            merchantName: merchant/name       # chemin imbriqué
            merchantDomain: merchant/domain
            merchantCountry: merchant/country
```

Le parseur XML désactive les entités externes et les DTD (protection XXE). Il accepte
les balises simples ou les chemins imbriqués avec `/` ou `.`.

### Champs normalisés

| Champ TrustDeal | Rôle | Exemple de colonne |
|---|---|---|
| `externalId` | Identifiant de la ligne chez le partenaire | `aw_product_id` |
| `gtin` | EAN/GTIN, clé de déduplication produit | `ean` |
| `title` | Titre du produit | `product_name` |
| `brand` | Marque | `brand_name` |
| `category` | Catégorie | `merchant_category` |
| `description` | Description | `description` |
| `price` | Prix produit | `search_price` |
| `shipping` | Frais de livraison | `delivery_cost` |
| `currency` | Devise | `currency` |
| `url` | URL de l'offre (affiliation conservée) | `aw_deep_link` |
| `inStock` | Disponibilité | `in_stock` |
| `couponCode` | Code promo éventuel | `voucher_code` |
| `merchantName` | Nom du marchand | `merchant_name` |
| `merchantDomain` | Domaine du marchand | `merchant_domain` |
| `merchantLegalName` | Raison sociale | `merchant_legal_name` |
| `merchantSiren` | SIREN/SIRET | `merchant_siren` |
| `merchantCountry` | Pays | `country` |
| `merchantDomainCreatedAt` | Création du domaine | `domain_created_at` |
| `merchantRating` | Note /5 | `merchant_rating` |
| `merchantReviewCount` | Nombre d'avis | `review_count` |
| `merchantAcceptsCard` | Paiement carte | `accepts_card` |
| `merchantAcceptsPaypal` | PayPal | `accepts_paypal` |
| `merchantWireOnly` | Virement uniquement | `wire_only` |
| `merchantReturnDays` | Délai de retour | `return_days` |
| `merchantHasCgv` | CGV présentes | `has_cgv` |
| `merchantHasContactPage` | Page contact | `has_contact_page` |
| `merchantIncidents` | Incidents connus | `incidents` |

Les clés absentes du mapping utilisent **le même nom que le champ TrustDeal**. Un flux
qui contient déjà `gtin`, `title`, `price`, `url` et `merchantDomain` fonctionne donc
sans mapping explicite.

### CSV sans en-tête

Si `has-header: false`, le mapping peut contenir des **index de colonne** :

```yaml
has-header: false
mapping:
  gtin: "0"
  title: "1"
  price: "2"
  url: "3"
  merchantDomain: "4"
```

### Prix et devises

Le parseur accepte les formats courants :

- `12,90` → 12.90
- `12.90` → 12.90
- `1.234,56 €` → 1234.56
- `1,234.56 USD` → 1234.56
- `1.234` → 1234 (séparateur de milliers)

La devise n'est **pas convertie** dans le MVP. Si un flux mélange plusieurs devises,
prévoyez une conversion en amont ou un champ `currency` fiable.

### Qualité et idempotence

- Une ligne sans GTIN, titre, domaine, prix ou URL HTTP(S) est **ignorée et comptée**
  dans `itemsSkipped`.
- Le GTIN est la clé produit. À défaut, le connecteur utilise `externalId` comme
  repli : la déduplication est alors moins fiable, mais la collecte ne casse pas.
- Relancer la collecte met à jour les offres et les relevés du jour, sans doublon.
- Si **tous** les flux échouent, la collecte est marquée `FAILED`. Si un seul flux
  échoue, les autres continuent et l'échec est journalisé.

### Tester sans compte affilié

Un fixture CSV est fourni dans les tests :

```bash
cd backend
mvn test -Dtest=AffiliateIngestionTest
```

Il valide la lecture, le mapping, l'upsert et l'idempotence sans réseau.

### Limites à connaître

- **Chaque flux a son mapping** : prévoyez 10–20 minutes par nouveau partenaire.
- Les flux affiliés sont souvent mis à jour **1 à 4 fois par jour**, pas en temps réel.
- Certains réseaux exigent une clé dans l'URL ou un en-tête : utilisez le champ
  `location` et, si besoin, un profil de configuration par environnement.
- Les données vendeur sont souvent **incomplètes** : sans SIREN, avis ni ancienneté,
  la confiance reste faible. C'est volontaire.
- Pas d'historique de prix au départ : le score de deal se construit au fil des jours.
- **Légal** : n'utilisez que des flux auxquels vous avez droit, respectez les CGU du
  réseau, mentionnez l'affiliation et ne contournez aucune protection.

### Obtenir un flux affilié

1. Créez un compte **éditeur/publi** gratuit chez Awin, Effiliation, Kwanko, CJ ou
   Rakuten.
2. Demandez l'accès aux programmes marchands qui vous intéressent.
3. Une fois accepté, récupérez l'URL du flux produit (CSV/XML) et votre clé.
4. Renseignez `location` et `mapping` dans `application.yml`.
5. Lancez la collecte et vérifiez `itemsRead`, `itemsCreated`, `itemsSkipped`.

> Un flux affilié ne donne pas seulement des prix : il fournit souvent le stock, le
> GTIN, la catégorie et un lien tracké. C'est la source la plus rentable à intégrer
> en premier pour la couverture.

---

## 3. Architecture du pipeline

```mermaid
flowchart LR
    S1[Flux affilié JSON/XML/CSV] --> C[OfferConnector]
    S2[API marchande] --> C
    S3[Flux partenaire] --> C
    C --> N[Normalisation<br/>GTIN, marque, catégorie, prix]
    N --> V{Qualité<br/>valide ?}
    V -- non --> X[Ignorée + comptée]
    V -- oui --> D[Déduplication<br/>GTIN + domaine]
    D --> P[Upsert produit]
    D --> M[Upsert marchand]
    D --> O[Upsert offre]
    O --> H[Relevé de prix<br/>1 / marchand / produit / jour]
    H --> DB[(Base)]
    O --> DB
    DB --> T[TrustEngine]
    DB --> DS[DealService<br/>médiane 90 j]
```

### Contrat de connecteur

```java
public interface OfferConnector {
    String sourceId();
    List<RawOffer> fetch();
}
```

`RawOffer` est un DTO neutre : identifiant externe, GTIN, titre, marque, catégorie,
description, informations marchand, prix, livraison, devise, URL, stock, code promo.

Ajouter une source = ajouter une classe, pas modifier le moteur :

```java
@Component
public class AwinCsvConnector implements OfferConnector {

    @Override
    public String sourceId() { return "awin-fr"; }

    @Override
    public List<RawOffer> fetch() {
        // 1. télécharger le flux avec le token partenaire
        // 2. parser le CSV
        // 3. mapper chaque ligne vers RawOffer
        // 4. retourner la liste
    }
}
```

Le reste (validation, déduplication, prix, journal) est mutualisé.

---

## 4. Normalisation

| Champ | Règle |
|---|---|
| GTIN/EAN | Chiffres uniquement, zéro initial conservé, validation de la clé de contrôle |
| Domaine marchand | minuscules, sans schéma ni chemin (`https://Shop.com/x` → `shop.com`) |
| Prix | `BigDecimal`, 2 décimales, devise EUR pour le MVP |
| Livraison | `0` si inconnue, jamais `null` en base |
| Disponibilité | `true` par défaut si le flux ne précise pas |
| Catégorie | taxonomie interne (`High-Tech`, `Gaming`, `Maison`, `Livres`, `Sport`, `Divers`) |
| URL | `http(s)` obligatoire, paramètres d'affiliation conservés |
| Marque | normalisée pour le matching d'intérêts |

### Clés d'identité

- **Produit** : GTIN en priorité. À défaut, empreinte `marque + titre normalisé` (phase 2).
- **Offre** : `(produit, domaine marchand)`. Un marchand ne peut avoir qu'une offre active
  par produit dans le MVP.
- **Relevé de prix** : `(produit, marchand, date)` — un seul point par jour.

---

## 5. Contrôles qualité

Une ligne est ignorée (et comptée dans `itemsSkipped`) si :

- GTIN, titre, domaine ou URL manquant ;
- prix absent, nul ou négatif ;
- URL non HTTP(S) ;
- marchand non identifiable.

Contrôles recommandés en production :

- fraîcheur du flux (alerte si aucune collecte depuis 24 h) ;
- variation de prix aberrante (> 80 % en un jour) ;
- doublons de GTIN avec titres incohérents ;
- stock négatif ou prix barré incohérent ;
- domaine marchand absent de la liste de confiance ;
- détection de codes promo expirés.

---

## 6. Historique de prix

Le prix de référence est la **médiane des relevés des 90 derniers jours**, pas le prix barré
du marchand.

- Un point est enregistré à chaque collecte, mais **un seul par jour** : une nouvelle
  collecte le même jour met à jour le point existant.
- Les points sont conservés même si l'offre disparaît : l'historique reste exploitable.
- Prévoir une purge/archivage au-delà de 24 mois et une agrégation quotidienne pour les
  produits à fort volume.
- Pour un lancement, prévoir un **backfill** à partir des flux historiques ou d'un
  partenaire de données prix.

---

## 7. Planification et exploitation

| Sujet | Recommandation |
|---|---|
| Fréquence | Flux affiliés : 1 à 4 fois/jour ; APIs marchandes : 15 min à 1 h |
| Déclenchement | `@Scheduled` par source, ou ordonnanceur externe (Quartz, Kubernetes CronJob) |
| Concurrence | verrou global pour éviter les doublons de relevés |
| Retries | backoff exponentiel, maximum 3 tentatives, alerte après échec |
| Rate limiting | respecter les quotas du partenaire, espacer les appels |
| Idempotence | upsert par clés métier, jamais d'insertion aveugle |
| Journal | `IngestionRun` : source, dates, statut, lus/créés/mis à jour/ignorés, message |
| Observabilité | métriques par source, alerte si flux périmé ou taux d'échec élevé |
| Audit | archiver le payload brut (S3/stockage objet) pour rejouer un import |

### Dans le MVP

- `DemoAffiliateFeedConnector` lit `backend/src/main/resources/feeds/demo-affiliate.json`.
- `OfferIngestionService` normalise, déduplique et historise.
- `IngestionOrchestrator` verrouille, journalise et peut tourner via cron
  (`trustdeal.ingestion.scheduled-enabled=true`).
- `POST /api/ingestion/run` déclenche une collecte ; `GET /api/ingestion/runs` expose le
  journal.
- Le bouton **« Synchroniser les flux »** de l'UI appelle ce endpoint puis recharge les
  offres.

Le flux de démonstration contient 4 lignes :

1. nouvelle offre JBL chez PixelStore → créée ;
2. nouvelle offre Sony chez AudioPlus (produit existant, marchand nouveau) → créée ;
3. mise à jour de la TV LG chez TechNova → mise à jour ;
4. prix à 0 → ignorée.

Relancer la collecte ne crée aucun doublon et ne duplique pas le relevé du jour.

---

## 8. Cadre légal et éthique

- **Affiliation** : mentionner la rémunération éventuelle et respecter les règles du réseau.
- **ToS / robots.txt** : vérifier les conditions avant toute collecte, surtout communautaire.
- **Propriété intellectuelle** : ne pas recopier des avis ou contenus sans licence.
- **RGPD/CNIL** : ne collecter aucune donnée personnelle inutile ; minimiser, documenter,
  limiter la conservation. Les données vendeur publiques restent des données à gérer.
- **Transparence** : afficher la source et la date de dernière vérification d'une offre.
- **Pas de contournement** : ni captcha, ni paywall, ni limitation technique.
- **Honnêteté** : un score de confiance est un indicateur, jamais une garantie.

---

## 9. Feuille de route collecte

| Priorité | Action |
|---|---|
| 1 | ✅ Connecteur CSV/XML générique + mapping configurable (`affiliate`) |
| 2 | ✅ Connecteur Shopify pour les marchands partenaires |
| 3 | Enrichissement SIREN via API INSEE + WHOIS/RDAP |
| 4 | Alertes de fraîcheur et tableau de bord des sources |
| 5 | Backfill d'historique de prix |
| 6 | Signal communautaire (RSS) avec vérification à la source |
| 7 | Ingestion temps réel par webhooks marchands |

## 2.2 Awin — feedList (découverte automatique des flux)

Awin fournit un fichier CSV listant tous les flux produits accessibles au publisher :

```text
https://ui.awin.com/productdata-darwin-download/publisher/{publisherId}/{datafeedsApiKey}/1/feedList
```

- `{publisherId}` = votre Publisher ID.
- `{datafeedsApiKey}` = clé datafeed (différente de la clé API Publisher).
- Ne jamais committer cette URL/clé (elle contient un secret). La stocker en variable d'env.

Colonnes utiles : `Advertiser Name`, `Membership Status`, `Feed ID`, `Language`, `Primary Region`, `Last Imported`, `No of products`, `URL`.

Usage recommandé :
1. Télécharger le `feedList`.
2. Filtrer `Membership Status=active/joined`, langue/région cible (ex. `fr`/`FR`), feeds récemment importés.
3. Prendre les URLs de flux sélectionnés (format CSV/gzip) et les configurer comme sources `affiliate`.
4. Lancer l’ingestion en arrière-plan (job) ; l’UI lit uniquement la base.

À implémenter ensuite dans TrustDeal : connecteur `feedList` qui découvre les flux automatiquement (avec filtres + limite max de flux pour éviter les imports massifs).
