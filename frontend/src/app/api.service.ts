import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, of } from 'rxjs';
import { environment } from '../environments/environment';
import {
  AgentResponse,
  AlertItem,
  Deal,
  DealDetail,
  IngestionRun,
  Interest,
  MerchantTrust,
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
}

@Injectable({ providedIn: 'root' })
export class ApiService {
  private readonly http = inject(HttpClient);
  private readonly base = '/api';
  private readonly useMocks = environment.useMocks;
  private interests = [...MOCK_INTERESTS];

  listDeals(filters: DealFilters = {}): Observable<Deal[]> {
    if (this.useMocks) {
      let deals = [...MOCK_DEALS];
      if (filters.category) deals = deals.filter(d => d.category.toLowerCase() === filters.category!.toLowerCase());
      if (filters.maxPrice != null) deals = deals.filter(d => d.totalPrice <= filters.maxPrice!);
      if (filters.minTrust != null) deals = deals.filter(d => d.trustScore >= filters.minTrust!);
      if (filters.q) {
        const q = filters.q.toLowerCase();
        deals = deals.filter(d => (d.title + ' ' + d.brand + ' ' + d.merchantName).toLowerCase().includes(q));
      }
      return of(deals.sort((a, b) => b.dealScore - a.dealScore));
    }
    let params = new HttpParams();
    if (filters.category) params = params.set('category', filters.category);
    if (filters.maxPrice != null) params = params.set('maxPrice', filters.maxPrice);
    if (filters.minTrust != null) params = params.set('minTrust', filters.minTrust);
    if (filters.q) params = params.set('q', filters.q);
    return this.http.get<Deal[]>(`${this.base}/deals`, { params });
  }

  getDeal(id: number | string): Observable<DealDetail> {
    if (this.useMocks) return of(mockDealDetail(Number(id)));
    return this.http.get<DealDetail>(`${this.base}/deals/${id}`);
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
