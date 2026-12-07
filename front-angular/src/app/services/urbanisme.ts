import { Injectable, inject } from '@angular/core';
import { ApiService } from '../core/api/api.service';
import { avecQuery } from '../shared/utils/query';


export interface DossierUrbanisme {
  id: string;
  numero: string;
  contribuableId: string;
  type: string;
  description?: string;
  surface?: number;
  localisation?: string;
  nature?: string;
  montant: number;
  agent: string;
  statut: string;
  date?: string;
  createdAt: string;
  updatedAt: string;
  contribuable?: {
    id: string;
    nom: string;
    prenom: string;
    nin: string;
    telephone: string;
    adresse: string;
  };
}

export interface UrbanismeStats {
  total: number;
  enAttente: number;
  valide: number;
  rejete: number;
  montantTotal: number;
  totalDossiers?: number;
  dossiersEnAttente?: number;
  dossiersValides?: number;
  dossiersRejetes?: number;
  recettes?: number;
  /** Montant des dossiers encore en attente (recette possible si validés). */
  montantEnAttente?: number;
  parType?: Array<{ type: string; total: number; valides: number; rejetes: number; recettes: number }>;
  parMois?: Array<{ mois: string; deposes: number; valides: number; recettes: number }>;
}

@Injectable({ providedIn: 'root' })
export class UrbanismeApi {
  private readonly api = inject(ApiService);


  async getDossiersUrbanisme(params?: {
  page?: number;
  limit?: number;
  statut?: string;
  type?: string;
  year?: number;
}): Promise<{ data: DossierUrbanisme[]; meta: { page: number; limit: number; total: number } }> {
  const { data, meta } = await this.api.requestWithMeta<DossierUrbanisme[]>(
    avecQuery('/urbanisme', { page: params?.page || undefined, limit: params?.limit || undefined, statut: params?.statut, type: params?.type, year: params?.year || undefined }),
  );
  const dossiers = Array.isArray(data) ? data : [];
  return { data: dossiers, meta: meta ?? { page: 1, limit: dossiers.length, total: dossiers.length } };
}

  async getDossierById(id: string): Promise<DossierUrbanisme> {
  return this.api.request<DossierUrbanisme>(`/urbanisme/${id}`);
}

  async createDossierUrbanisme(data: {
  contribuableId: string;
  type: string;
  description?: string;
  surface?: number;
  localisation?: string;
  nature?: string;
  montant?: number;
  statut?: string;
}): Promise<DossierUrbanisme> {
  return this.api.request<DossierUrbanisme>('/urbanisme', {
    method: 'POST',
    body: data,
  });
}

  async updateDossierUrbanisme(id: string, data: Partial<DossierUrbanisme>): Promise<DossierUrbanisme> {
  return this.api.request<DossierUrbanisme>(`/urbanisme/${id}`, {
    method: 'PUT',
    body: data,
  });
}

  async deleteDossierUrbanisme(id: string): Promise<void> {
  await this.api.request(`/urbanisme/${id}`, {
    method: 'DELETE',
  });
}

  async getUrbanismeStats(year?: number): Promise<UrbanismeStats> {
  const query = year ? `?year=${year}` : '';
  return this.api.request<UrbanismeStats>(`/urbanisme/statistiques${query}`);
}
}
