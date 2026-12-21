export interface TrustSignal {
  label: string;
  score: number;
  weight: number;
  detail: string;
}

export interface TrustScore {
  score: number;
  confidence: number;
  level: 'FAIBLE' | 'MOYEN' | 'ÉLEVÉ';
  signals: TrustSignal[];
  flags: string[];
  computedAt: string;
}

export interface Deal {
  offerId: number;
  title: string;
  brand: string;
  category: string;
  merchantName: string;
  merchantDomain: string;
  country?: string | null;
  price: number;
  listPrice?: number | null;
  shipping: number;
  totalPrice: number;
  referencePrice: number;
  discountPct: number;
  promo?: boolean;
  promoType?: 'PRIX_BARRE' | 'BAISSE_PRIX' | 'CODE_PROMO' | null;
  trustScore: number;
  trustLevel: 'FAIBLE' | 'MOYEN' | 'ÉLEVÉ';
  dealScore: number;
  explanation: string;
  url: string;
  couponCode: string | null;
  suspicious: boolean;
  flags: string[];
  imageUrl?: string | null;
  featured?: boolean;
  hotLevel?: string | null;
  urlVerified?: boolean;
}

export interface PricePoint {
  date: string;
  price: number;
}

export interface DealSocial {
  temperature: number;
  hotVotes: number;
  coldVotes: number;
  commentsCount: number;
  myVote: number | null;
}

export interface DealComment {
  id: number;
  parentId?: number | null;
  authorName: string;
  content: string;
  createdAt: string;
  likes?: number;
  likedByMe?: boolean;
}

export interface DealDetail {
  deal: Deal;
  history: PricePoint[];
  trust: TrustScore;
  social?: DealSocial;
  comments?: DealComment[];
}

export interface MerchantTrust {
  id: number;
  name: string;
  domain: string;
  description: string;
  trust: TrustScore;
}

export interface Interest {
  id: number;
  userId: string;
  type: 'CATEGORY' | 'BRAND' | 'KEYWORD';
  value: string;
  maxPrice: number | null;
  active: boolean;
}

export interface AlertItem {
  id: number;
  reason: string;
  createdAt: string;
  read: boolean;
  productTitle: string;
  merchantName: string;
  price: number;
  offerId: number;
}

export interface AgentResponse {
  answer: string;
  deals: Deal[];
  steps: string[];
}

export interface IngestionRun {
  id: number;
  source: string;
  startedAt: string;
  finishedAt: string | null;
  status: 'SUCCESS' | 'FAILED';
  itemsRead: number;
  itemsCreated: number;
  itemsUpdated: number;
  itemsSkipped: number;
  message: string;
}

export interface PageResponse<T> {
  items: T[];
  page: number;
  size: number;
  total: number;
  totalPages: number;
}
