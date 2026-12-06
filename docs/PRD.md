# TrustDeal — PRD (MVP)

## 1. Problème

Les applications de bons plans optimisent le prix affiché, pas la sécurité de l'achat.
Résultat :

- des « promotions » calculées sur des prix barrés artificiels ;
- des vendeurs inconnus ou récents mis en avant au même niveau que des marchands fiables ;
- des utilisateurs qui doivent croiser manuellement avis, SIREN, CGV et historique de prix ;
- des offres trop belles qui sont en réalité des arnaques (virement, faux site, produit
  contrefait).

## 2. Vision

Devenir l'application de référence pour **acheter au bon prix chez le bon vendeur**, avec une
recommandation explicable et honnête. TrustDeal ne promet pas le risque zéro : il rend le
risque lisible.

## 3. Utilisateurs cibles

| Persona | Besoin | Douleur |
|---|---|---|
| Camille, 29 ans, acheteuse tech | Un casque au meilleur prix sans se faire piéger | Ne sait pas vérifier un site inconnu |
| Karim, 38 ans, parent | Équiper la maison avec un budget maîtrisé | Compare 6 sites, doute des prix barrés |
| Léa, 24 ans, étudiante | Petits budgets, bonnes affaires | Tombe sur des vendeurs éphémères |
| Marc, 45 ans, acheteur averti | Gagner du temps | Veut comprendre pourquoi une offre est recommandée |

## 4. Périmètre MVP

### Inclus

- Catalogue de démonstration : 6 vendeurs, 12 produits, 14 offres.
- Moteur de confiance explicable (6 signaux pondérés).
- Score de bon plan : remise vs médiane 90 j, confiance, intérêts.
- Détection et pénalisation des offres suspectes.
- Fiche offre avec historique de prix et détail des signaux.
- Gestion des intérêts (catégorie, marque, mot-clé, budget indicatif).
- Agent conversationnel : budget, recherche, vérification, recommandation, étapes visibles.
- Alertes de démonstration.
- UI française responsive.

### Exclu du MVP

- Scraping réel et intégrations marchands.
- Paiement, affiliation, comptes utilisateurs.
- Vérification SIREN/INSEE en temps réel.
- Application mobile native.
- Modération communautaire.

## 5. Exigences fonctionnelles

| ID | Exigence | Critère d'acceptation |
|---|---|---|
| F1 | Lister les offres | Tri par score décroissant, filtres catégorie/prix/confiance/recherche |
| F2 | Calculer la remise | Référence = médiane des relevés 90 j ; jamais le prix barré |
| F3 | Scorer la confiance | 6 signaux pondérés, score 0–100, niveau + confiance données |
| F4 | Expliquer | Chaque offre affiche une phrase compréhensible et ses points d'attention |
| F5 | Détecter le risque | Offre suspecte pénalisée ×0,30 et signalée visuellement |
| F6 | Historique | Fiche avec courbe, médiane, min, max |
| F7 | Intérêts | Ajout/suppression, pris en compte dans le score |
| F8 | Agent | Extrait un budget en euros, répond en français, affiche ses étapes |
| F9 | Alertes | Liste avec motif, produit, vendeur, prix, offre liée |
| F10 | Honnêteté | Aucun libellé « sans risque » ou « garanti » |

## 6. Exigences non fonctionnelles

- **Performance** : liste < 300 ms sur le jeu de démo ; build Angular initial < 1 Mo.
- **Robustesse** : fonctionne sans clé API ; erreurs API affichées en français.
- **Testabilité** : moteur déterministe couvert par tests unitaires + endpoints par tests
  d'intégration.
- **Accessibilité** : contrastes élevés, navigation clavier, labels de formulaire.
- **Évolutivité** : monolithe modulaire, frontières `trust`, `deals`, `ai`, `api` ; migration
  PostgreSQL et extraction de services possibles sans réécriture du domaine.

## 7. Indicateurs de succès (post-MVP)

- Taux de clics vers une offre à confiance ≥ 60.
- Part d'offres signalées « à risque » évitées.
- Temps moyen pour trouver une offre satisfaisante.
- Taux de réponses de l'agent jugées utiles.
- Écart entre prix payé et médiane 90 j (objectif : sous la médiane).

## 8. Risques et parades

| Risque | Impact | Parade |
|---|---|---|
| Faux sentiment de sécurité | Confiance utilisateur | Vocabulaire de risque, confiance sur les données, avertissements |
| Données vendeur incomplètes | Score injuste | Afficher la couverture, ne pas pénaliser silencieusement |
| Manipulation des avis | Score faussé | Pondérer le volume, futures sources externes |
| Dépendance à un LLM | Coût, latence, panne | Fallback local déterministe |
| Scraping fragile | Données obsolètes | Horodater chaque relevé, futures APIs partenaires |

## 9. Différenciation

Dealabs excelle sur la communauté et le volume d'offres. TrustDeal se différencie sur :

1. **La confiance vendeur au cœur du classement**, pas en filtre secondaire.
2. **L'explication systématique** de chaque recommandation.
3. **La détection active des faux bons plans** (remise + paiement + identité).
4. **Un agent qui agit** : budget, recherche, vérification, recommandation.
5. **Des idées absentes du marché** : trust receipt, achat conditionnel, coût réel total,
   radar d'obsolescence, agent red-team, négociation collective.

## 10. Roadmap

| Étape | Contenu |
|---|---|
| MVP (fait) | Démo Spring Boot + Angular, trust engine, agent local |
| V1 | PostgreSQL, authentification, ingestion réelle, SIREN/INSEE, emails d'alerte |
| V2 | Trust receipt, achat conditionnel, coût réel total, extension navigateur |
| V3 | Négociation agentique, achats groupés, détection d'obsolescence, API partenaires |
