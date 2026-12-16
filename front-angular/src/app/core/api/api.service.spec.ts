import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { firstValueFrom } from 'rxjs';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { ApiError } from './api.models';
import { ApiService } from './api.service';

describe('ApiService', () => {
  let api: ApiService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    api = TestBed.inject(ApiService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it("renvoie les données de l'enveloppe", async () => {
    const reponse = api.request<{ id: string }>('/motos/1');
    http.expectOne('/api/v1/motos/1').flush({ success: true, data: { id: '1' } });
    expect(await reponse).toEqual({ id: '1' });
  });

  it('envoie le corps tel quel, sans clé d’idempotence par défaut', async () => {
    const reponse = api.request('/motos/1', { method: 'PUT', body: { etat: 'ACTIF' } });
    const req = http.expectOne('/api/v1/motos/1');
    expect(req.request.method).toBe('PUT');
    expect(req.request.body).toEqual({ etat: 'ACTIF' });
    expect(req.request.headers.has('idempotency-key')).toBe(false);
    req.flush({ success: true, data: null });
    await reponse;
  });

  it('ajoute une clé d’idempotence différente à chaque création idempotente', async () => {
    const premiere = api.request('/motos', { method: 'POST', idempotent: true, body: {} });
    const seconde = api.request('/motos', { method: 'POST', idempotent: true, body: {} });
    const [a, b] = http.match('/api/v1/motos');
    const cleA = a.request.headers.get('idempotency-key');
    expect(cleA).toBeTruthy();
    expect(cleA).not.toBe(b.request.headers.get('idempotency-key'));
    a.flush({ success: true, data: null });
    b.flush({ success: true, data: null });
    await Promise.all([premiere, seconde]);
  });

  it('garde la méta de pagination', async () => {
    const reponse = api.requestWithMeta<string[]>('/motos?page=2');
    http.expectOne('/api/v1/motos?page=2').flush({ success: true, data: ['a'], meta: { page: 2, limit: 1, total: 3 } });
    expect(await reponse).toEqual({ data: ['a'], meta: { page: 2, limit: 1, total: 3 } });
  });

  it('montre le message du serveur avec son code', async () => {
    const reponse = api.request('/motos');
    http.expectOne('/api/v1/motos').flush({ success: false, message: 'Matricule déjà enregistré' }, { status: 409, statusText: 'Conflict' });
    const erreur = await reponse.catch((e: unknown) => e);
    expect(erreur).toBeInstanceOf(ApiError);
    expect(erreur).toMatchObject({ message: 'Matricule déjà enregistré', status: 409 });
  });

  it('dit quels champs corriger, sans répéter une même raison', async () => {
    const reponse = api.request('/contribuables');
    const details = ['Nom requis', 'Numéro de téléphone invalide', 'Nom requis'].map((message) => ({ field: 'champ', message }));
    http.expectOne('/api/v1/contribuables').flush({ success: false, message: 'Données invalides', details }, { status: 400, statusText: 'Bad Request' });
    await expect(reponse).rejects.toThrow('Données invalides : Nom requis, Numéro de téléphone invalide');
  });

  it('explique une panne réseau', async () => {
    const reponse = firstValueFrom(api.get('/motos'));
    http.expectOne('/api/v1/motos').error(new ProgressEvent('error'), { status: 0 });
    await expect(reponse).rejects.toThrow('Impossible de se connecter au serveur');
  });

  it('getPage fournit une méta par défaut', async () => {
    const page = firstValueFrom(api.getPage<string>('/motos', { search: '', page: 1 }));
    http.expectOne('/api/v1/motos?page=1').flush({ success: true, data: ['a', 'b'] });
    expect(await page).toEqual({ data: ['a', 'b'], meta: { page: 1, limit: 2, total: 2 } });
  });

  it('text : envoie la méthode et le corps, renvoie le contenu', async () => {
    const csv = api.text('/audit/export', { method: 'POST', body: { year: 2026 } });
    const req = http.expectOne('/api/v1/audit/export');
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toEqual({ year: 2026 });
    req.flush(new Blob(['date;action\n']));
    expect(await csv).toBe('date;action\n');
  });

  it("un téléchargement refusé montre le message du serveur", async () => {
    const csv = api.text('/audit/export', { method: 'POST', body: {} });
    http.expectOne('/api/v1/audit/export').flush(new Blob([JSON.stringify({ success: false, message: 'Accès refusé' })]), { status: 403, statusText: 'Forbidden' });
    await expect(csv).rejects.toMatchObject({ message: 'Accès refusé', status: 403 });
  });
});
