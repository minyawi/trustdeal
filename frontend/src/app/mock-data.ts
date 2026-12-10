import { AgentResponse, AlertItem, Deal, DealDetail, IngestionRun, Interest, MerchantTrust } from './models';

const today = new Date().toISOString().slice(0, 10);
const daysAgo = (n: number) => {
  const d = new Date();
  d.setDate(d.getDate() - n);
  return d.toISOString().slice(0, 10);
};

const MOCK_DEALS_RAW: Deal[] = [
  {
    offerId: 1, title: 'Casque Sony WH-1000XM5', brand: 'Sony', category: 'High-Tech',
    merchantName: 'TechNova', merchantDomain: 'technova.example', price: 329, shipping: 0, totalPrice: 329,
    referencePrice: 399, discountPct: 17.5, trustScore: 98, trustLevel: 'FAIBLE', dealScore: 86.2,
    explanation: '✅ Bon plan : 18 % sous le prix médian 90 j (399,00 €). Vendeur TechNova — risque faible (98/100). Prix total 329,00 € (livraison incluse).',
    url: 'https://technova.example/sony-wh1000xm5', couponCode: null, suspicious: false, flags: []
  },
  {
    offerId: 2, title: 'Machine à café Delonghi Magnifica S', brand: 'DeLonghi', category: 'Maison',
    merchantName: 'MaisonDirect', merchantDomain: 'maisondirect.example', price: 249, shipping: 0, totalPrice: 249,
    referencePrice: 329, discountPct: 24.3, trustScore: 92, trustLevel: 'FAIBLE', dealScore: 84.1,
    explanation: '✅ Bon plan : 24 % sous le prix médian 90 j (329,00 €). Vendeur MaisonDirect — risque faible (92/100). Prix total 249,00 € (livraison incluse).',
    url: 'https://maisondirect.example/delonghi-magnifica-s', couponCode: 'CAFE20', suspicious: false, flags: []
  },
  {
    offerId: 3, title: 'TV OLED LG C4 55 pouces', brand: 'LG', category: 'High-Tech',
    merchantName: 'TechNova', merchantDomain: 'technova.example', price: 1199, shipping: 0, totalPrice: 1199,
    referencePrice: 1499, discountPct: 20.0, trustScore: 98, trustLevel: 'FAIBLE', dealScore: 82.0,
    explanation: '✅ Bon plan : 20 % sous le prix médian 90 j (1499,00 €). Vendeur TechNova — risque faible (98/100). Prix total 1199,00 € (livraison incluse).',
    url: 'https://technova.example/tv-lg-c4-55-promo', couponCode: 'TV50', suspicious: false, flags: []
  },
  {
    offerId: 4, title: 'Tapis de yoga antidérapant', brand: 'ZenMove', category: 'Sport',
    merchantName: 'ZenMove', merchantDomain: 'zenmove.example', price: 24.9, shipping: 3.9, totalPrice: 28.8,
    referencePrice: 34.9, discountPct: 28.7, trustScore: 74, trustLevel: 'MOYEN', dealScore: 71.5,
    explanation: '✅ Bon plan : 29 % sous le prix médian 90 j (34,90 €). Vendeur ZenMove — risque moyen (74/100). Prix total 28,80 € (livraison incluse).',
    url: 'https://zenmove.example/tapis-yoga', couponCode: null, suspicious: false, flags: ['Peu d\'avis vérifiés']
  },
  {
    offerId: 5, title: 'MacBook Air M2 13" 256 Go', brand: 'Apple', category: 'High-Tech',
    merchantName: 'ElectroPasCher', merchantDomain: 'electropascher.example', price: 699, shipping: 0, totalPrice: 699,
    referencePrice: 1199, discountPct: 41.7, trustScore: 13, trustLevel: 'ÉLEVÉ', dealScore: 9.8,
    explanation: '⚠️ Méfiance : 42 % sous le prix médian 90 j (1199,00 €). Vendeur ElectroPasCher — risque élevé (13/100). Prix total 699,00 € (livraison incluse). Points d\'attention : Identité légale manquante, Domaine très récent, Virement uniquement, Nombreux incidents signalés, Prix anormalement bas, Offre à risque.',
    url: 'https://electropascher.example/macbook-air-m2', couponCode: null, suspicious: true,
    flags: ['Identité légale manquante', 'Domaine très récent', 'Virement uniquement', 'Nombreux incidents signalés', 'Prix anormalement bas', 'Offre à risque']
  },
  {
    offerId: 6, title: 'Console PlayStation 5 Slim', brand: 'Sony', category: 'Gaming',
    merchantName: 'ElectroPasCher', merchantDomain: 'electropascher.example', price: 349, shipping: 0, totalPrice: 349,
    referencePrice: 549, discountPct: 36.4, trustScore: 13, trustLevel: 'ÉLEVÉ', dealScore: 8.5,
    explanation: '⚠️ Méfiance : 36 % sous le prix médian 90 j (549,00 €). Vendeur ElectroPasCher — risque élevé (13/100). Prix total 349,00 € (livraison incluse). Points d\'attention : Virement uniquement, Offre à risque.',
    url: 'https://electropascher.example/ps5-slim', couponCode: null, suspicious: true,
    flags: ['Virement uniquement', 'Offre à risque', 'Prix anormalement bas']
  }
];

// La démo Cloudflare utilise les mocks : on les marque comme promotions vérifiées
// pour illustrer le badge, sans jamais prétendre à un « risque zéro ».
export const MOCK_DEALS: Deal[] = MOCK_DEALS_RAW.map((deal) => ({
  ...deal,
  country: 'FR',
  promo: true,
  promoType: deal.couponCode ? 'CODE_PROMO' : 'BAISSE_PRIX',
  listPrice: deal.referencePrice,
}));

export const MOCK_MERCHANTS: MerchantTrust[] = [
  { id: 1, name: 'TechNova', domain: 'technova.example', description: 'Marchand high-tech fiable avec service client réactif.', trust: { score: 98, confidence: 100, level: 'FAIBLE', computedAt: new Date().toISOString(), flags: [], signals: [
    { label: 'Identité légale', score: 100, weight: 20, detail: 'SIREN et raison sociale vérifiés.' },
    { label: 'Ancienneté du domaine', score: 95, weight: 15, detail: 'Domaine créé il y a plus de 5 ans.' },
    { label: 'Réputation', score: 96, weight: 25, detail: '4.7/5 sur 2400 avis.' },
    { label: 'Paiement & remboursement', score: 100, weight: 15, detail: 'Carte et PayPal acceptés.' },
    { label: 'Politiques de vente', score: 100, weight: 15, detail: 'Retours 30 jours, CGV et contact présents.' },
    { label: 'Litiges', score: 100, weight: 10, detail: 'Aucun incident majeur signalé.' }
  ]}},
  { id: 2, name: 'ElectroPasCher', domain: 'electropascher.example', description: 'Vendeur récent avec signaux de risque importants.', trust: { score: 13, confidence: 50, level: 'ÉLEVÉ', computedAt: new Date().toISOString(), flags: ['Identité légale manquante', 'Domaine très récent', 'Virement uniquement'], signals: [
    { label: 'Identité légale', score: 0, weight: 20, detail: 'Aucune entité légale vérifiée.' },
    { label: 'Ancienneté du domaine', score: 10, weight: 15, detail: 'Domaine créé il y a moins de 6 mois.' },
    { label: 'Réputation', score: 20, weight: 25, detail: 'Peu d\'avis, note faible.' },
    { label: 'Paiement & remboursement', score: 0, weight: 15, detail: 'Virement uniquement.' },
    { label: 'Politiques de vente', score: 20, weight: 15, detail: 'Politiques incomplètes.' },
    { label: 'Litiges', score: 10, weight: 10, detail: '12 incidents signalés.' }
  ]}},
];

export const MOCK_INTERESTS: Interest[] = [
  { id: 1, userId: 'demo', type: 'CATEGORY', value: 'High-Tech', maxPrice: 500, active: true },
  { id: 2, userId: 'demo', type: 'BRAND', value: 'Sony', maxPrice: null, active: true },
  { id: 3, userId: 'demo', type: 'KEYWORD', value: 'café', maxPrice: 300, active: true },
  { id: 4, userId: 'demo', type: 'KEYWORD', value: 'yoga', maxPrice: 60, active: true },
];

export const MOCK_ALERTS: AlertItem[] = [
  { id: 1, reason: 'Baisse de prix détectée (-18%)', createdAt: new Date().toISOString(), read: false, productTitle: 'Casque Sony WH-1000XM5', merchantName: 'TechNova', price: 329, offerId: 1 },
  { id: 2, reason: 'Offre suspecte : prix anormalement bas', createdAt: new Date().toISOString(), read: false, productTitle: 'MacBook Air M2 13" 256 Go', merchantName: 'ElectroPasCher', price: 699, offerId: 5 },
];

export const MOCK_INGESTION_SOURCES = ['affiliate', 'shopify'];
export const MOCK_INGESTION_RUNS: IngestionRun[] = [
  { id: 1, source: 'affiliate', startedAt: new Date().toISOString(), finishedAt: new Date().toISOString(), status: 'SUCCESS', itemsRead: 3, itemsCreated: 3, itemsUpdated: 0, itemsSkipped: 0, message: 'Collecte terminée' },
];

export function mockDealDetail(id: number): DealDetail {
  const deal = MOCK_DEALS.find(d => d.offerId === id) ?? MOCK_DEALS[0];
  const merchant = MOCK_MERCHANTS.find(m => m.domain === deal.merchantDomain) ?? MOCK_MERCHANTS[0];
  const base = deal.referencePrice || deal.price;
  const history = Array.from({ length: 12 }, (_, i) => ({
    date: daysAgo((11 - i) * 7),
    price: Math.round((base * (0.95 + (i % 4) * 0.03)) * 100) / 100,
  }));
  history.push({ date: today, price: deal.price });
  return { deal, history, trust: { ...merchant.trust, computedAt: new Date().toISOString() } };
}

export function mockAgentAnswer(message: string): AgentResponse {
  const q = message.toLowerCase();
  const budgetMatch = q.match(/(\d{1,6})\s*(?:€|euros?)/);
  const budget = budgetMatch ? Number(budgetMatch[1]) : null;
  let deals = MOCK_DEALS.filter(d => !d.suspicious);
  if (q.includes('sony') || q.includes('casque')) deals = deals.filter(d => d.brand.toLowerCase().includes('sony') || d.title.toLowerCase().includes('casque'));
  if (q.includes('café') || q.includes('cafe')) deals = deals.filter(d => d.category === 'Maison' || d.title.toLowerCase().includes('café'));
  if (q.includes('yoga') || q.includes('sport')) deals = deals.filter(d => d.category === 'Sport');
  if (budget) deals = deals.filter(d => d.totalPrice <= budget);
  if (deals.length === 0) deals = MOCK_DEALS.filter(d => !d.suspicious).slice(0, 2);

  const top = deals.slice(0, 3);
  const answer = top.length
    ? `Voici ce que j'ai trouvé pour vous :\n\n${top.map((d, i) => `${i + 1}. ${d.title} — ${d.price} € chez ${d.merchantName} (confiance ${d.trustLevel.toLowerCase()}, ${d.trustScore}/100)`).join('\n')}\n\nConseil : privilégiez les offres avec un score de confiance ≥ 80 et vérifiez le prix total (livraison incluse).`
    : "Je n'ai trouvé aucune offre correspondant à votre demande. Essayez d'élargir le budget ou la catégorie.";

  return {
    answer,
    deals: top,
    steps: [
      'Analyse de la demande et détection du budget',
      budget ? `Budget détecté : ${budget} €` : 'Aucun budget strict détecté',
      'Recherche des offres correspondantes',
      'Vérification de la confiance de chaque marchand',
      'Calcul du prix médian 90 jours et du score de deal',
      'Classement et génération de la recommandation',
    ],
  };
}
