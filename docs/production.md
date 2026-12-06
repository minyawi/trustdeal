# Passage en production — guide pratique

Ce document répond à trois questions :

1. que faut-il pour passer de la démo à la production ?
2. comment récupérer « tous les deals », et est-ce gratuit ou payant ?
3. comment fonctionne l'agent IA, combien coûte-t-il, et comment plafonner la dépense ?

---

## 1. État actuel vs production

| Sujet | MVP actuel | Production |
|---|---|---|
| Base de données | H2 en mémoire | PostgreSQL managé + sauvegardes |
| Schéma | `ddl-auto: create-drop` | Flyway, `ddl-auto: validate` |
| Authentification | utilisateur `demo` en dur | OAuth2/JWT, `userId` issu du token |
| Données | seed + flux JSON local | connecteurs réels + planification |
| CORS | `localhost:4200` | domaine(s) de production uniquement |
| Secrets | variables d'environnement | coffre-fort (Vault, SSM, secrets manager) |
| HTTPS | non | reverse proxy TLS (Caddy, Nginx, ALB) |
| Limitation de débit | non | Bucket4j / API gateway |
| Observabilité | logs + actuator | métriques, traces, alertes, dashboards |
| Sauvegardes | aucune | PITR + export quotidien |
| CI/CD | commandes manuelles | pipeline build/test/image/déploiement |
| Légal | mentions de démo | CGU, confidentialité, cookies, affiliation |

### Ce qui bloque un vrai lancement aujourd'hui

- `DataSeeder` injecte des données de démo à chaque démarrage.
- `DealService`, `InterestController` et `AlertController` utilisent l'utilisateur `"demo"`.
- Les connecteurs réels (affilié CSV/XML, Shopify) existent, mais aucun flux de production
  n'est encore configuré avec des identifiants/partenaires validés.
- Pas d'authentification, donc pas d'isolation des données.
- H2 ne persiste rien.
- CORS limité à localhost.
- Aucune limitation de débit : l'agent IA pourrait être abusé.

---

## 2. Checklist de mise en production

### Infrastructure

1. **PostgreSQL** managé (Neon, Supabase, RDS, Cloud SQL) avec sauvegarde automatique.
2. **Flyway** : versionner le schéma, supprimer `create-drop`.
3. **Reverse proxy** TLS + compression + en-têtes de sécurité.
4. **Stockage objet** (S3/R2) pour archiver les payloads bruts des flux.
5. **Domaine** + DNS + certificat automatique.
6. **Deux environnements** : staging et production, mêmes images.

### Sécurité

- Authentification (OAuth2/OIDC) et `userId` extrait du token, jamais du body.
- Autorisation : un utilisateur ne lit que ses intérêts et alertes.
- Rate limiting par IP et par utilisateur, surtout sur `/api/agent/chat`.
- Validation stricte des entrées, taille maximale des messages.
- Secrets hors du code, rotation documentée.
- Dépendances scannées (Dependabot, Trivy, OWASP Dependency-Check).
- En-têtes : HSTS, CSP, `X-Content-Type-Options`, `Referrer-Policy`.
- Journalisation sans données personnelles sensibles.

### Données

- Connecteurs réels (voir section 4).
- Planification par source + verrou anti-concurrence (déjà en place).
- Alertes de fraîcheur : aucun flux depuis 24 h = alerte.
- Qualité : prix aberrants, GTIN incohérents, doublons.
- Backfill de l'historique de prix.
- Politique de rétention (ex. 24 mois de relevés).

### Exploitation

- Healthchecks `/actuator/health` (déjà exposé).
- Métriques : latence API, taux d'erreur, collectes réussies/échouées, coût IA.
- Logs structurés + corrélation.
- Alertes : API down, flux périmé, budget IA dépassé, erreurs 5xx.
- Runbook : redémarrage, restauration, incident flux, incident paiement.
- Tests de charge sur `/api/deals` et `/api/agent/chat`.

### Légal et produit

- CGU, politique de confidentialité, cookies, contact.
- Mention claire de l'affiliation et de la rémunération éventuelle.
- Avertissement : score de confiance = indicateur, pas garantie.
- Conformité RGPD : minimisation, base légale, durée de conservation, droits.
- Si scraping : vérification des ToS et de `robots.txt`, aucun contournement.

---

## 3. Hébergement : ordres de grandeur

| Option | Coût indicatif | Pour qui |
|---|---:|---|
| VPS 2 vCPU / 4 Go + Postgres | 10–30 €/mois | Lancement, faible trafic |
| PaaS (Railway, Render, Fly.io) | 10–40 €/mois | Itération rapide |
| AWS/GCP/Azure petit | 30–100 €/mois | Besoin de services managés |
| Domaine | 10–15 €/an | Toujours |
| Email transactionnel | 0–20 €/mois | Alertes |
| Monitoring | 0–30 €/mois | Métriques et alertes |

À prévoir en plus : le coût des données premium et de l'IA (sections suivantes), et le temps
de développement des connecteurs.

---

## 4. Récupérer les deals : gratuit ou payant ?

### La réponse courte

**Il n'existe pas d'API gratuite universelle qui donne « tous les deals ».** La couverture
se construit source par source, avec des contrats et des contraintes techniques.

Le modèle économique classique :

- **accès aux flux affiliés** : souvent gratuit après validation, mais rémunéré à la
  commission sur les ventes ;
- **APIs marchandes** : gratuites, mais nécessitent un accord par marchand ;
- **données premium** (historique de prix, comparateurs) : payantes ;
- **scraping** : « gratuit » en apparence, mais coûte proxies, infrastructure et risque
  juridique.

### Tableau des sources

| Source | Coût | Conditions / limites |
|---|---|---|
| Awin, Effiliation, Kwanko, CJ, Rakuten, Tradedoubler | 0 € pour adhérer | Validation du compte, commission sur ventes, formats variables |
| Amazon PA-API | 0 € | Éligibilité liée à des ventes qualifiées ; quotas |
| eBay Browse / Partner API | 0 € | Quotas gratuits, puis limites ; conditions API |
| Shopify `/products.json` | 0 € par marchand | Pas un catalogue global ; accord marchand ; ToS |
| WooCommerce / PrestaShop / Magento | 0 € | Nécessite un accès par marchand |
| Google Merchant Center / Idealo | Partenariat | Conditions strictes, pas d'accès public universel |
| APIs d'historique de prix (Keepa, etc.) | Payant | Abonnement selon volume et pays |
| APIs de scraping (ScraperAPI, Bright Data…) | Payant | 30–500 €/mois selon volume, proxies inclus |
| Proxies résidentiels | Payant | 5–50 €/mois et plus |
| Dealabs / communautés | À vérifier | Pas d'API publique garantie ; RSS/ToS ; ne pas scraper sans accord |
| INSEE Sirene (SIREN) | 0 € | API publique avec quotas |
| WHOIS/RDAP | 0 € | Quotas et rate limits |

### Ce que ça implique concrètement

- Commencer par **1 ou 2 réseaux affiliés** couvrant plusieurs centaines de marchands :
  le connecteur `affiliate` lit déjà leurs flux CSV/XML avec un mapping configurable.
- Ajouter des **APIs marchandes** pour les partenaires stratégiques.
- Utiliser les communautés comme **signal**, pas comme source de prix.
- Construire son propre **historique de prix** : c'est le vrai actif, et il est gratuit à
  produire une fois la collecte en place.
- Prévoir un budget **juridique** avant tout scraping.

### Coût à l'échelle (ordre de grandeur)

Pour 100 000 offres et 1 million de relevés de prix par jour :

- stockage : quelques Go par mois, coût faible ;
- base PostgreSQL : le poste principal (10–100 €/mois selon l'instance) ;
- bande passante et parsing : inclus dans l'hébergement ;
- données premium : le poste le plus variable.

Le vrai coût n'est pas le stockage, c'est **l'intégration et la maintenance des sources**.

---

## 5. L'agent IA : fonctionnement, coût, plafonds

### Comment il fonctionne

L'agent n'envoie **pas** votre base à un LLM pour « trouver » des offres. Le pipeline est
déterministe :

```
message utilisateur
  → AgentService : extraction du budget (regex euros)
  → DealService : recherche, médiane 90 j, score, confiance
  → AiAdvisor : rédaction de la réponse
      ├─ sans clé API → template local gratuit
      └─ avec clé    → appel chat/completions (top 5 offres)
```

Le LLM ne fait que **formuler** une recommandation déjà calculée. Cela limite les
hallucinations et permet de fonctionner sans IA payante.

**L'IA ne cherche pas les deals elle-même** : elle n'a ni accès web, ni outil, ni requête
base. Les offres viennent des connecteurs. Pour la rendre autonome, il faudrait ajouter du
tool calling + une API de recherche externe + des garde-fous. Détail :
[`ai-et-sources.md`](ai-et-sources.md).

### Gratuit ou payant ?

| Mode | Coût | Qualité |
|---|---:|---|
| Local (sans clé) | **0 €** | Déterministe, un peu rigide |
| OpenAI-compatible (clé) | Payant à l'usage | Plus naturel, plus contextuel |
| Modèle local (Ollama) | 0 € marginal | Nécessite une machine adaptée |

### Estimation du coût

Formule :

```
coût = tokens_entrée × prix_entrée / 1 000 000
     + tokens_sortie × prix_sortie / 1 000 000
```

Ordre de grandeur pour une requête (5 offres, réponse courte) :

- ~600 à 900 tokens d'entrée ;
- ~150 à 250 tokens de sortie ;
- avec un petit modèle, quelques dixièmes de centime par requête.

Exemple : 10 000 requêtes/mois représentent généralement **quelques dollars**, pas des
centaines. Vérifiez les prix actuels du modèle choisi : ils changent.

### Les plafonds implémentés dans TrustDeal

L'agent applique désormais des garde-fous **avant** chaque appel payant :

| Réglage | Valeur par défaut | Effet |
|---|---:|---|
| `trustdeal.ai.max-output-tokens` | 300 | Limite la longueur de réponse |
| `trustdeal.ai.daily-requests-per-user` | 20 | Quota quotidien par utilisateur |
| `trustdeal.ai.monthly-budget-usd` | 5.0 | Budget mensuel global |
| `trustdeal.ai.input-price-per-million-usd` | 0.15 | Estimation du coût |
| `trustdeal.ai.output-price-per-million-usd` | 0.60 | Estimation du coût |

Comportement :

- si un plafond est atteint, l'agent **bascule en réponse locale gratuite** ;
- l'utilisateur voit une mention explicite ;
- la consommation est agrégée par utilisateur et par jour dans `ai_usage` ;
- `GET /api/ai/usage?userId=demo` expose le coût du mois, le quota et le reste disponible ;
- `userId` peut être transmis dans `POST /api/agent/chat` (`{ "message": "...", "userId": "..." }`).

### Plafonds complémentaires recommandés en production

1. **Plafond côté fournisseur** : budget et alertes dans le projet OpenAI.
2. **Rate limiting HTTP** par IP et par compte (avant même l'agent).
3. **Authentification obligatoire** pour éviter l'abus anonyme.
4. **Cache** des questions fréquentes (réponses identiques).
5. **Contexte tronqué** : 3 à 5 offres maximum, jamais tout le catalogue.
6. **Timeout + retries + circuit breaker** sur l'appel distant.
7. **Modèle moins cher** pour les questions simples, modèle plus fort pour les cas complexes.
8. **Journal d'audit** : qui a appelé, quand, combien de tokens, quel coût.
9. **Prompt injection** : ne jamais exécuter d'instruction contenue dans un champ produit.
10. **Kill switch** : variable d'environnement pour désactiver l'IA distante instantanément.

### Exemple de configuration production

```yaml
trustdeal:
  ai:
    api-key: ${OPENAI_API_KEY}
    model: ${OPENAI_MODEL:gpt-4o-mini}
    max-output-tokens: 250
    daily-requests-per-user: 10
    monthly-budget-usd: 20
    input-price-per-million-usd: 0.15
    output-price-per-million-usd: 0.60
  ingestion:
    scheduled-enabled: true
    cron: "0 0 */4 * * *"
```

---

## 6. Plan de migration recommandé

| Étape | Action | Critère de sortie |
|---|---|---|
| 1 | PostgreSQL + Flyway | démarrage sans `create-drop`, données persistées |
| 2 | Authentification + `userId` réel | deux comptes isolés |
| 3 | Secrets + CORS + HTTPS | scan de sécurité basique OK |
| 4 | Configurer un flux affilié réel + planification (connecteur CSV/XML déjà prêt) | 1 source ingérée automatiquement |
| 5 | Observabilité + alertes | flux périmé détecté en < 1 h |
| 6 | Plafonds IA + rate limiting | budget mensuel non dépassable |
| 7 | Pages légales + affiliation | conformité minimale |
| 8 | Staging + test de charge | pic supporté, plan de rollback |
| 9 | Go-live | sauvegardes et runbook validés |

---

## 7. Variables d'environnement

```bash
# Base
DB_URL=jdbc:postgresql://...
DB_USER=trustdeal
DB_PASSWORD=...

# IA (optionnel)
OPENAI_API_KEY=sk-...
OPENAI_BASE_URL=https://api.openai.com/v1
OPENAI_MODEL=gpt-4o-mini
AI_MONTHLY_BUDGET_USD=20
AI_DAILY_REQUESTS_PER_USER=10

# Collecte
INGESTION_SCHEDULED=true
INGESTION_CRON="0 0 */4 * * *"

# Sécurité
CORS_ORIGINS=https://trustdeal.fr
```

---

## 8. Résumé honnête

- **Prod** : le code est un bon MVP, mais H2, l'absence d'auth et les données de démo
  empêchent un lancement public immédiat.
- **Deals** : pas de catalogue gratuit universel. Les flux affiliés sont le meilleur
  rapport couverture/coût ; les APIs marchandes sont les plus fiables ; le scraping est un
  dernier recours coûteux et risqué.
- **IA** : le mode local est gratuit et suffisant pour démarrer. Le mode distant coûte
  quelques centimes pour des milliers de requêtes, et les plafonds sont déjà codés :
  quota quotidien, budget mensuel, tokens de sortie, bascule locale automatique.
