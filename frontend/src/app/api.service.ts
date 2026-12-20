import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, of } from 'rxjs';
import { environment } from '../environments/environment';
import {
  AgentResponse,
  AlertItem,
  Deal,
  DealComment,
  DealDetail,
  DealSocial,
  IngestionRun,
  Interest,
  MerchantTrust,
  PageResponse,
} from './models';
import {
  MOCK_ALERTS,
  MOCK_DEALS,
  MOCK_INGESTION_RUNS,
  MOCK_INGESTION_SOURCES,
  MOCK_INTERESTS,
  MOCK_MERCHANTS,
  mockAgentAnswer,
  mockDealDetail,
} from './mock-data';

export interface DealFilters {
  category?: string;
  maxPrice?: number | null;
  minTrust?: number | null;
  q?: string;
  promoOnly?: boolean;
  country?: string;
  interestId?: number | null;
  page?: number;
  size?: number;
}

@Injectable({ providedIn: 'root' })
export class ApiService {
  private readonly http = inject(HttpClient);
  private readonly base = '/api';
  private readonly useMocks = environment.useMocks;
  private interests = [...MOCK_INTERESTS];

  listDeals(filters: DealFilters = {}): Observable<PageResponse<Deal>> {
    const page = filters.page ?? 0;
    const size = filters.size ?? 20;
    if (this.useMocks) {
      let deals = [...MOCK_DEALS];
      if (filters.promoOnly) deals = deals.filter(d => d.promo !== false);
      if (filters.country && filters.country !== 'ALL') {
        deals = deals.filter(d => (d.country ?? 'FR') === filters.country);
      }
      if (filters.category) deals = deals.filter(d => d.category.toLowerCase() === filters.category!.toLowerCase());
      if (filters.maxPrice != null) deals = deals.filter(d => d.totalPrice <= filters.maxPrice!);
      if (filters.minTrust != null) deals = deals.filter(d => d.trustScore >= filters.minTrust!);
      if (filters.q) {
        const q = filters.q.toLowerCase();
        deals = deals.filter(d => (d.title + ' ' + d.brand + ' ' + d.merchantName).toLowerCase().includes(q));
      }
      deals = deals.sort((a, b) => b.dealScore - a.dealScore);
      const total = deals.length;
      const from = Math.min(page * size, total);
      const to = Math.min(from + size, total);
      return of({ items: deals.slice(from, to), page, size, total, totalPages: Math.max(1, Math.ceil(total / size)) });
    }
    let params = new HttpParams();
    if (filters.category) params = params.set('category', filters.category);
    if (filters.maxPrice != null) params = params.set('maxPrice', filters.maxPrice);
    if (filters.minTrust != null) params = params.set('minTrust', filters.minTrust);
    if (filters.q) params = params.set('q', filters.q);
    params = params.set('promo', String(filters.promoOnly ?? true));
    params = params.set('country', filters.country ?? 'FR');
    if (filters.interestId != null) params = params.set('interestId', filters.interestId);
    params = params.set('page', page).set('size', size);
    return this.http.get<PageResponse<Deal>>(`${this.base}/deals`, { params });
  }

  getDeal(id: number | string): Observable<DealDetail> {
    if (this.useMocks) return of(mockDealDetail(Number(id)));
    return this.http.get<DealDetail>(`${this.base}/deals/${id}`);
  }

  voteDeal(id: number | string, value: number): Observable<DealSocial> {
    if (this.useMocks) return of({ temperature: value, hotVotes: value > 0 ? 1 : 0, coldVotes: value < 0 ? 1 : 0, commentsCount: 0, myVote: value });
    return this.http.post<DealSocial>(`${this.base}/deals/${id}/vote`, { value, userId: 'demo' });
  }

  getDealComments(id: number | string): Observable<DealComment[]> {
    if (this.useMocks) return of([]);
    return this.http.get<DealComment[]>(`${this.base}/deals/${id}/comments`);
  }

  submitDeal(payload: any, userId: string): Observable<any> {
    if (this.useMocks) return of({ accepted: true, offerId: 999, discountPct: 30, message: 'Deal accepté (mock).' });
    return this.http.post<any>(`${this.base}/deals/submit?userId=${encodeURIComponent(userId)}`, payload);
  }

  addDealComment(id: number | string, content: string, authorName = 'Utilisateur', parentId?: number | null): Observable<DealComment> {
    if (this.useMocks) return of({ id: Date.now(), authorName, content, createdAt: new Date().toISOString(), parentId: parentId ?? null, likes: 0, likedByMe: false });
    return this.http.post<DealComment>(`${this.base}/deals/${id}/comments`, { content, authorName, userId: 'demo', parentId: parentId ?? null });
  }

  likeDealComment(dealId: number | string, commentId: number): Observable<DealComment> {
    if (this.useMocks) return of({ id: commentId, authorName: '', content: '', createdAt: new Date().toISOString(), likes: 1, likedByMe: true });
    return this.http.post<DealComment>(`${this.base}/deals/${dealId}/comments/${commentId}/like`, { userId: 'demo' });
  }

  getMerchants(): Observable<MerchantTrust[]> {
    if (this.useMocks) return of(MOCK_MERCHANTS);
    return this.http.get<MerchantTrust[]>(`${this.base}/merchants`);
  }

  getInterests(): Observable<Interest[]> {
    if (this.useMocks) return of(this.interests);
    return this.http.get<Interest[]>(`${this.base}/interests`);
  }

  addInterest(type: string, value: string, maxPrice: number | null): Observable<Interest> {
    if (this.useMocks) {
      const item: Interest = { id: Math.max(0, ...this.interests.map(i => i.id)) + 1, userId: 'demo', type: type as Interest['type'], value, maxPrice, active: true };
      this.interests = [...this.interests, item];
      return of(item);
    }
    return this.http.post<Interest>(`${this.base}/interests`, { type, value, maxPrice });
  }

  deleteInterest(id: number): Observable<void> {
    if (this.useMocks) {
      this.interests = this.interests.filter(i => i.id !== id);
      return of(void 0);
    }
    return this.http.delete<void>(`${this.base}/interests/${id}`);
  }

  getAlerts(): Observable<AlertItem[]> {
    if (this.useMocks) return of(MOCK_ALERTS);
    return this.http.get<AlertItem[]>(`${this.base}/alerts`);
  }

  ask(message: string): Observable<AgentResponse> {
    if (this.useMocks) return of(mockAgentAnswer(message));
    return this.http.post<AgentResponse>(`${this.base}/agent/chat`, { message });
  }

  runIngestion(): Observable<IngestionRun[]> {
    if (this.useMocks) return of(MOCK_INGESTION_RUNS);
    return this.http.post<IngestionRun[]>(`${this.base}/ingestion/run`, {});
  }

  getIngestionRuns(): Observable<IngestionRun[]> {
    if (this.useMocks) return of(MOCK_INGESTION_RUNS);
    return this.http.get<IngestionRun[]>(`${this.base}/ingestion/runs`);
  }

  getIngestionSources(): Observable<string[]> {
    if (this.useMocks) return of(MOCK_INGESTION_SOURCES);
    return this.http.get<string[]>(`${this.base}/ingestion/sources`);
  }
}
