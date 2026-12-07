import { describe, expect, it, vi } from 'vitest';
import { ApiService, RequestOptions } from './api.service';
import { CollectionApi } from './collection-api';

type Pecheur = { id: string; nom: string };

function faux(reponse: unknown, meta?: unknown) {
  const request = vi.fn<(chemin: string, options?: RequestOptions) => Promise<unknown>>(() => Promise.resolve(reponse));
  const requestWithMeta = vi.fn<(chemin: string) => Promise<unknown>>(() => Promise.resolve({ data: reponse, meta }));
  return { api: { request, requestWithMeta } as unknown as ApiService, request, requestWithMeta };
}

describe('CollectionApi', () => {
  it('page : omet les filtres vides et garde la méta', async () => {
    const { api, requestWithMeta } = faux([{ id: '1', nom: 'Diatta' }], { page: 1, limit: 10, total: 1 });
    const page = await new CollectionApi<Pecheur, { nom: string }>(api, '/quai-peche/pecheurs').page({ year: 2026, page: 1, limit: 10, search: '', statut: undefined });
    expect(requestWithMeta).toHaveBeenCalledWith('/quai-peche/pecheurs?year=2026&page=1&limit=10');
    expect(page).toEqual({ data: [{ id: '1', nom: 'Diatta' }], meta: { page: 1, limit: 10, total: 1 } });
  });

  it('liste : chemin nu sans paramètres, tableau vide si la réponse n’en est pas un', async () => {
    const { api, request } = faux(null);
    expect(await new CollectionApi<Pecheur, { nom: string }>(api, '/quai-peche/camions').liste()).toEqual([]);
    expect(request).toHaveBeenCalledWith('/quai-peche/camions');
  });

  it('creer est idempotent ; modifier et supprimer visent l’identifiant', async () => {
    const { api, request } = faux({ id: '7', nom: 'Sané' });
    const pecheurs = new CollectionApi<Pecheur, { nom: string }>(api, '/quai-peche/pecheurs');
    await pecheurs.creer({ nom: 'Sané' });
    await pecheurs.modifier('7', { nom: 'Sané Badji' });
    await pecheurs.supprimer('7');
    expect(request.mock.calls).toEqual([
      ['/quai-peche/pecheurs', { method: 'POST', idempotent: true, body: { nom: 'Sané' } }],
      ['/quai-peche/pecheurs/7', { method: 'PUT', body: { nom: 'Sané Badji' } }],
      ['/quai-peche/pecheurs/7', { method: 'DELETE' }],
    ]);
  });
});
