import { Routes } from '@angular/router';

export const routes: Routes = [
  {
    path: '',
    loadComponent: () =>
      import('./deals/deals.component').then((m) => m.DealsComponent),
  },
  {
    path: 'deals/:id',
    loadComponent: () =>
      import('./deals/deal-detail.component').then((m) => m.DealDetailComponent),
  },
  {
    path: 'interests',
    loadComponent: () =>
      import('./interests/interests.component').then((m) => m.InterestsComponent),
  },
  {
    path: 'agent',
    loadComponent: () =>
      import('./agent/agent.component').then((m) => m.AgentComponent),
  },
  {
    path: 'merchants',
    loadComponent: () =>
      import('./trust/merchants.component').then((m) => m.MerchantsComponent),
  },
  { path: '**', redirectTo: '' },
];
