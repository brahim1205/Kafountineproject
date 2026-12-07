import { pageQuery } from '../../shared/utils/query';
import { PageMeta } from './api.models';
import { ApiService } from './api.service';

export type ParamsListe = Record<string, string | number | undefined>;

function avecQuery(chemin: string, params: ParamsListe = {}): string {
  const query = pageQuery(params);
  return query ? `${chemin}?${query}` : chemin;
}

/**
 * Accès CRUD à une collection REST (`chemin`, `chemin/:id`) : liste paginée ou complète,
 * création idempotente, modification et suppression. Un service métier en déclare une par collection.
 */
export class CollectionApi<T, Creation, Modification = Partial<Creation>> {
  constructor(
    private readonly api: ApiService,
    private readonly chemin: string,
  ) {}

  page(params: ParamsListe): Promise<{ data: T[]; meta: PageMeta }> {
    return this.api.requestWithMeta<T[]>(avecQuery(this.chemin, params)).then(({ data, meta }) => ({
      data: Array.isArray(data) ? data : [],
      meta: meta ?? { page: 1, limit: data?.length ?? 0, total: data?.length ?? 0 },
    }));
  }

  async liste(params?: ParamsListe): Promise<T[]> {
    const data = await this.api.request<T[]>(avecQuery(this.chemin, params));
    return Array.isArray(data) ? data : [];
  }

  creer(payload: Creation): Promise<T> {
    return this.api.request<T>(this.chemin, { method: 'POST', idempotent: true, body: payload });
  }

  modifier(id: string, payload: Modification): Promise<T> {
    return this.api.request<T>(`${this.chemin}/${id}`, { method: 'PUT', body: payload });
  }

  async supprimer(id: string): Promise<void> {
    await this.api.request<void>(`${this.chemin}/${id}`, { method: 'DELETE' });
  }
}
