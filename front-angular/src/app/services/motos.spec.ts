import { TestBed } from '@angular/core/testing';
import { describe, expect, it, vi } from 'vitest';
import { ApiService } from '../core/api/api.service';
import { MotosApi } from './motos';

function motosApi(motos: { id: string; matricule: string; permis?: string }[]) {
  const request = vi.fn(() => Promise.resolve(motos));
  TestBed.configureTestingModule({ providers: [{ provide: ApiService, useValue: { request } }] });
  return { api: TestBed.inject(MotosApi), request };
}

describe('MotosApi.validateMotoDuplicates', () => {
  it('repère matricule et permis déjà pris, sans tenir compte de la casse', async () => {
    const { api } = motosApi([{ id: 'm1', matricule: 'DK-123-AB', permis: 'P-9' }]);
    expect(await api.validateMotoDuplicates('dk-123-ab', 'p-9')).toEqual({ matriculeExists: true, permisExists: true });
  });

  it('ignore la moto en cours de modification', async () => {
    const { api } = motosApi([{ id: 'm1', matricule: 'DK-123-AB', permis: 'P-9' }]);
    expect(await api.validateMotoDuplicates('DK-123-AB', 'P-9', 'm1')).toEqual({ matriculeExists: false, permisExists: false });
  });

  it("n'interroge pas le serveur sans permis saisi", async () => {
    const { api, request } = motosApi([]);
    expect(await api.validateMotoDuplicates('DK-1', undefined)).toEqual({ matriculeExists: false, permisExists: false });
    expect(request).toHaveBeenCalledTimes(1);
  });
});
