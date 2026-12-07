import { Injectable, inject } from '@angular/core';
import { enListe, ResultatListe } from '../core/api/liste';
import { ApiService } from '../core/api/api.service';


const MAX_CONTRIBUABLES_LIMIT = 100;

function clampContribuablesLimit(limit?: number): number | undefined {
  if (typeof limit !== 'number' || Number.isNaN(limit)) {
    return undefined;
  }

  return Math.min(Math.max(Math.trunc(limit), 1), MAX_CONTRIBUABLES_LIMIT);
}

export type Contribuable = {
  id: string;
  nin: string | null;
  nom: string;
  prenom: string;
  telephone: string;
  email?: string;
  adresse: string;
  zone?: string;
  profession?: string;
  typeContribuable?: string;
  isActive?: boolean;
};

type TelephoneCheckResponse = {
  exists: boolean;
  contribuable?: Contribuable | null;
};

@Injectable({ providedIn: 'root' })
export class ContribuablesApi {
  private readonly api = inject(ApiService);


  async listContribuables(params: { page?: number; limit?: number; search?: string; year?: number } = {}): Promise<Contribuable[]> {
  const query = new URLSearchParams();
  const limit = clampContribuablesLimit(params.limit);
  if (params.page) query.set('page', String(params.page));
  if (limit) query.set('limit', String(limit));
  if (params.search) query.set('search', String(params.search));
  if (params.year) query.set('year', String(params.year));
  const suffix = query.toString() ? `?${query.toString()}` : '';
  const result = await this.api.request<ResultatListe<Contribuable>>(`/contribuables${suffix}`);
  return enListe(result);
}

  async searchContribuablesPage(params: {
  page: number;
  limit: number;
  search?: string;
  statut?: 'actif' | 'inactif';
}): Promise<{ items: Contribuable[]; total: number }> {
  const query = new URLSearchParams({ page: String(params.page), limit: String(clampContribuablesLimit(params.limit) || 20) });
  if (params.search) query.set('search', params.search);
  if (params.statut) query.set('statut', params.statut);
  const { data, meta } = await this.api.requestWithMeta<ResultatListe<Contribuable>>(`/contribuables?${query.toString()}`);
  const items = enListe(data);
  return { items, total: meta?.total ?? items.length };
}

  async findContribuableByNin(nin: string): Promise<Contribuable | null> {
  const result = await this.api.request<ResultatListe<Contribuable>>(`/contribuables?search=${encodeURIComponent(nin)}&limit=20`);
  const items = enListe(result);
  const match = items.find((c) => String(c.nin) === String(nin));
  return match || null;
}

  async createContribuable(payload: {
  nin?: string;
  nom: string;
  prenom: string;
  telephone: string;
  adresse?: string;
  profession?: string;
  zone?: string;
  typeContribuable?: string;
  email?: string;
  dateNaiss?: string;
  lieuNaiss?: string;
}): Promise<Contribuable> {
  return this.api.request<Contribuable>('/contribuables', {
    method: 'POST',
    body: {
      nin: payload.nin,
      nom: payload.nom,
      prenom: payload.prenom,
      dateNaiss: payload.dateNaiss || '2000-01-01',
      lieuNaiss: payload.lieuNaiss || 'Non précisé',
      adresse: payload.adresse || 'Non précisée',
      telephone: payload.telephone,
      profession: payload.profession,
      zone: payload.zone,
      typeContribuable: payload.typeContribuable || 'PARTICULIER',
      email: payload.email,
      montantImpot: 1,
    },
  });
}

  async updateContribuable(id: string, payload: Partial<Contribuable>): Promise<Contribuable> {
  return this.api.request<Contribuable>(`/contribuables/${id}`, {
    method: 'PUT',
    body: payload,
  });
}

  async deleteContribuable(id: string) {
  return this.api.request<{ success?: boolean }>(`/contribuables/${id}`, {
    method: 'DELETE',
  });
}

  async ensureContribuableByIdentity(input: {
  cni: string;
  fullName: string;
  telephone: string;
  adresse?: string;
}): Promise<Contribuable> {
  if (!input.fullName || !input.telephone) {
    throw new Error('Le nom complet et le téléphone sont requis');
  }
  const cni = input.cni.trim();

  // La CNI est facultative ; quand elle est saisie, elle identifie le contribuable en priorité.
  const existing = cni ? await this.findContribuableByNin(cni) : null;
  if (existing) {
    // If found by CNI, check if the phone number is different
    // Update the phone if needed
    if (existing.telephone !== input.telephone) {
      try {
        await this.updateContribuable(existing.id, { telephone: input.telephone });
        return { ...existing, telephone: input.telephone };
      } catch {
        // Phone might already exist on another contribuable, continue with existing
      }
    }
    return existing;
  }

  // Sinon, le téléphone identifie un contribuable déjà enregistré.
  const parTelephone = await this.api.request<TelephoneCheckResponse>(`/contribuables/check-telephone?telephone=${encodeURIComponent(input.telephone)}`);
  if (parTelephone.exists && parTelephone.contribuable) return parTelephone.contribuable;

  // Try to create a new contribuable with error handling for duplicates
  const fullName = input.fullName || '';
  const chunks = fullName.trim().split(/\s+/).filter(Boolean);
  const prenom = chunks.shift() || 'Sans';
  const nom = chunks.join(' ') || 'Nom';
  
  try {
    return await this.createContribuable({
      nin: cni || undefined,
      nom,
      prenom,
      telephone: input.telephone,
      adresse: input.adresse,
    });
  } catch (createError) {
    // If we get a 409 conflict, it means the phone exists
    // Try one more time to find the existing record
    if (createError instanceof Error && (createError.message.includes('existe déjà') || createError.message.includes('409'))) {
      const result = await this.api.request<ResultatListe<Contribuable>>(`/contribuables?search=${encodeURIComponent(input.telephone)}&limit=1`);
      const items = enListe(result);
      if (items.length > 0) {
        return items[0];
      }
    }
    throw createError;
  }
}
}
