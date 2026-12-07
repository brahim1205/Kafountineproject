import { TestBed } from '@angular/core/testing';
import { describe, expect, it, vi } from 'vitest';
import { ApiService } from '../core/api/api.service';
import { UrbanismeApi } from './urbanisme';

describe('UrbanismeApi.getDossiersUrbanisme', () => {
  it('garde le total du serveur pour paginer au-delà de la première page', async () => {
    const requestWithMeta = vi.fn(() => Promise.resolve({ data: [{ id: 'd1' }], meta: { page: 2, limit: 50, total: 120 } }));
    TestBed.configureTestingModule({ providers: [{ provide: ApiService, useValue: { requestWithMeta } }] });
    const resultat = await TestBed.inject(UrbanismeApi).getDossiersUrbanisme({ page: 2, limit: 50, statut: 'EN_ATTENTE' });
    expect(requestWithMeta).toHaveBeenCalledWith('/urbanisme?page=2&limit=50&statut=EN_ATTENTE');
    expect(resultat.meta.total).toBe(120);
  });
});
