# Comment fonctionnent l'IA et les sources dans TrustDeal

> Réponse courte : **l'IA ne cherche pas les deals toute seule**. Elle a besoin de
> sources. Les offres sont collectées par des connecteurs, stockées en base, puis
> filtrées et notées par du code déterministe. L'IA ne fait que **comprendre la
> question et rédiger la réponse** à partir des offres déjà présentes.

---

## 1. Le malentendu à lever

Quand on dit « IA », on imagine souvent un agent qui navigue sur Internet, compare
les prix en direct et découvre des promotions. **Ce n'est pas ce que fait TrustDeal
aujourd'hui.**

| Ce que l'IA fait | Ce que l'IA ne fait pas |
|---|---|
| Comprendre une question en français | Naviguer sur le web |
| Extraire un budget (« sous 400 € ») | Appeler une API marchande |
| Reformuler et expliquer un choix | Connaître un prix en temps réel |
| Signaler les risques d'une offre | Inventer une offre ou un vendeur |
| Conseiller parmi les offres fournies | Chercher dans toute la base |

Autrement dit : **les sources sont obligatoires**. Sans source, la base est vide et
l'IA ne peut rien recommander, même avec le meilleur modèle du monde.

---

## 2. Le flux complet, étape par étape

```mermaid
flowchart LR
    S[Sources<br/>flux affilié, Shopify, eBay…] --> C[Connecteurs<br/>OfferConnector]
    C --> V[Validation + normalisation<br/>OfferIngestionService]
    V --> DB[(Base<br/>produits, marchands, offres, prix)]
    DB --> D[Recherche + scoring<br/>DealService]
    DB --> T[Confiance vendeur<br/>TrustEngine]
    D --> A[AiAdvisor<br/>local ou LLM]
    T --> D
    Q[Question utilisateur] --> AG[AgentService]
    AG --> D
    A --> R[Réponse en français]
```

### Étape 1 — Collecte (aucune IA)

Les connecteurs récupèrent des données **autorisées** :

- flux affiliés CSV/XML (Awin, Effiliation, Kwanko, CJ, Rakuten…) ;
- catalogues Shopify publics ;
- APIs marchandes (eBay, Amazon PA-API, WooCommerce…) ;
- flux de démonstration pour les tests.

Chaque connecteur produit des `RawOffer`. Le reste du pipeline ne connaît que ce
format neutre.

### Étape 2 — Validation et normalisation (aucune IA)

`OfferIngestionService` :

- vérifie GTIN, titre, domaine, prix, URL ;
- ignore et compte les lignes invalides ;
- déduplique produit / marchand / offre ;
- enregistre **un seul relevé de prix par jour**.

### Étape 3 — Stockage (aucune IA)

La base contient les produits, les marchands, les offres et l'historique de prix.
C'est la **seule source de vérité** pour l'IA.

### Étape 4 — Recherche et scoring (aucune IA)

`DealService` :

- filtre par catégorie, budget, mots-clés, confiance minimale ;
- calcule la remise par rapport à la **médiane des 90 derniers jours** ;
- combine remise, confiance vendeur et intérêts ;
- détecte les offres suspectes.

`TrustEngine` calcule un score de confiance explicable à partir de six signaux
(identité légale, ancienneté du domaine, réputation, paiement, politiques, litiges).

### Étape 5 — Réponse (IA optionnelle)

`AgentService` extrait le budget de la question, appelle `DealService`, puis
`AiAdvisor` rédige la réponse.

- **Sans clé API** : réponse locale déterministe, gratuite, hors ligne.
- **Avec clé API** : le LLM reçoit la question + les **5 meilleures offres** et les
  reformule. Il ne voit pas toute la base et ne peut pas lancer de requête.

---

## 3. Ce que le LLM reçoit exactement

Le prompt contient uniquement :

1. la question de l'utilisateur ;
2. les 5 offres les mieux classées, avec titre, prix, marchand, niveau de risque,
   score de confiance, remise, prix total et indicateur de risque.

Le message système impose :

- répondre en français, en 4 phrases maximum ;
- **ne jamais inventer** d'offre ni de prix ;
- ne recommander que les offres à risque `FAIBLE` ou `MOYEN` ;
- ne jamais affirmer qu'un vendeur est « sans risque ».

Le modèle ne reçoit **ni accès base**, **ni accès web**, **ni outil**. Il ne peut donc
pas découvrir une offre qui n'est pas déjà en base.

---

## 4. Local ou distant : quel mode pour quoi ?

| | Mode local (par défaut) | Mode distant (optionnel) |
|---|---|---|
| Clé API | Aucune | `OPENAI_API_KEY` |
| Coût | 0 € | Payant, plafonné |
| Réseau | Inutile | Requis |
| Comportement | Réponse déterministe | Reformulation naturelle |
| Risque d'hallucination | Nul sur les offres | Réduit par le prompt, jamais nul |
| Bascule automatique | — | Oui, si quota/budget dépassé ou erreur |

Le mode distant est encadré par `AiBudgetGuard` : quota quotidien par utilisateur,
budget mensuel, tokens de sortie limités. En cas de dépassement, l'application
revient au mode local gratuit.

> Important : même en mode distant, **le LLM ne cherche pas**. Il rédige.

---

## 5. Pourquoi ne pas laisser l'IA chercher toute seule ?

Ce serait possible, mais cela demande une architecture supplémentaire et introduit
des risques :

| Risque | Conséquence |
|---|---|
| Hallucination | Le modèle invente un prix ou un vendeur |
| Fraîcheur | Les données d'entraînement sont obsolètes |
| Coût | Chaque recherche web/API est facturée |
| Légal | Scraping, robots.txt, conditions d'utilisation |
| Audit | Une décision non reproductible est difficile à défendre |
| Sécurité | Un agent qui agit seul peut être manipulé |

C'est pourquoi TrustDeal sépare volontairement :

- **le code déterministe** pour collecter, filtrer, scorer et vérifier ;
- **l'IA** pour expliquer et dialoguer.

Le score de confiance et le score de deal sont **reproductibles** : on peut les
auditer, les tester et les contester.

---

## 6. Peut-on rendre l'IA autonome plus tard ?

Oui, mais par étapes et avec des garde-fous. Il faudrait ajouter :

1. **du tool calling / function calling** au LLM ;
2. des outils explicites, par exemple :
   - `searchDeals(category, maxPrice, keywords)` → interroge la base ;
   - `getDeal(id)` → fiche détaillée ;
   - `getTrust(merchantDomain)` → signaux de confiance ;
   - `searchWeb(query)` → API de recherche externe ;
   - `fetchPage(url)` → lecture d'une page autorisée.
3. une **API de recherche externe** (Bing, Brave, Tavily, Google Programmable Search)
   avec clé et quota ;
4. une **liste blanche de domaines** et le respect de `robots.txt` / des CGU ;
5. une **revérification du prix** à la source avant d'afficher ;
6. des **citations** (URL + date) pour chaque affirmation ;
7. une **extension du budget guard** aux appels d'outils ;
8. une **validation humaine** pour toute action sensible (achat, message au vendeur).

Tant que ces briques ne sont pas là, l'IA de TrustDeal reste un **conseiller**, pas
un **chasseur autonome**. C'est un choix assumé, pas une limite technique.

---

## 7. Exemples concrets

### Exemple 1 — Question couverte par les sources

> « Je cherche un casque Sony sous 400 €. »

1. `AgentService` détecte le budget 400 €.
2. `DealService` filtre la catégorie High-Tech et le prix total.
3. `TrustEngine` calcule la confiance de chaque marchand.
4. Les 5 meilleures offres sont transmises à `AiAdvisor`.
5. La réponse cite des offres **réellement présentes en base**.

### Exemple 2 — Produit absent des sources

> « Trouve-moi une PS5 à 300 €. »

Si aucune offre correspondante n'est en base, l'IA répond qu'elle n'a rien trouvé.
Elle **n'invente pas** un prix ni un vendeur. Pour couvrir la PS5, il faut brancher
une source qui la référence (affilié, marketplace, marchand).

### Exemple 3 — Sans clé API

L'application répond avec le moteur local : liste des offres, scores, risques et
conseil générique. Aucun appel réseau, aucun coût.

---

## 8. Questions fréquentes

**L'IA peut-elle chercher elle-même sur Internet ?**
Non, pas dans l'état actuel. Elle n'a aucun outil web. Il faudrait l'ajouter
explicitement (voir section 6).

**L'IA connaît-elle les prix en direct ?**
Non. Elle ne voit que les prix collectés et stockés par les connecteurs.

**L'IA peut-elle inventer un bon plan ?**
Le prompt l'interdit et le code ne lui transmet que des offres existantes. Le risque
d'hallucination n'est jamais nul avec un LLM, mais il est fortement réduit.

**Faut-il une clé API pour que ça marche ?**
Non. Le mode local fonctionne sans clé, sans réseau et sans coût.

**Faut-il des sources pour que ça marche ?**
Oui. Sans source, il n'y a aucune offre à recommander. L'IA ne remplace pas la
collecte.

**Qui décide du classement ?**
`DealService` et `TrustEngine`, pas le LLM. Le classement est déterministe,
testable et auditable.

**Qui vérifie le vendeur ?**
`TrustEngine`, à partir de données collectées ou fournies. L'IA ne vérifie rien
elle-même.

---

## 9. Ajouter une source

1. Créer un `OfferConnector` (ou utiliser le connecteur affilié CSV/XML).
2. Configurer l'accès et le mapping dans `application.yml`.
3. Lancer `POST /api/ingestion/run`.
4. Vérifier `GET /api/ingestion/sources` et `GET /api/ingestion/runs`.

Le détail est dans [`ingestion.md`](ingestion.md). Une fois la source branchée,
l'IA peut immédiatement parler des nouvelles offres : elle lit la même base.

---

## 10. Résumé en une phrase

**Les sources fournissent les deals, le code les vérifie et les classe, l'IA les
explique.** L'IA n'est pas un moteur de recherche : c'est un rédacteur-conseiller
branché sur une base déjà alimentée.
