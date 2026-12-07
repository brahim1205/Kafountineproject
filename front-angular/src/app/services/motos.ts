import { Injectable, inject } from '@angular/core';
import { enListe, ResultatListe } from '../core/api/liste';
import { ApiService } from '../core/api/api.service';
import { PageMeta } from '../core/api/api.models';
import { pageQuery } from '../shared/utils/query';

/** Un changement de propriétaire ou de conducteur, tel qu'il a été déclaré. */
export type ChangementMoto = {
  id: string;
  role: 'PROPRIETAIRE' | 'CONDUCTEUR';
  ancien: string | null;
  nouveau: string | null;
  motif: string | null;
  par: string | null;
  date: string;
};

export type Moto = {
  id: string;
  matricule: string;
  marque: string;
  modele: string;
  annee: number;
  couleur?: string | null;
  proprietaireId: string;
  conducteurId?: string | null;
  permis?: string | null;
  statut?: string;
  photo?: string | null;
  proprietaire?: {
    id: string;
    nom: string;
    prenom: string;
    nin?: string;
    telephone?: string;
    cni?: string;
  };
  conducteur?: {
    id: string;
    nom: string;
    prenom: string;
    nin?: string;
    telephone?: string;
    cni?: string;
  };
  enRetard?: boolean;
  montantPenalite?: number;
  prochainPaiement?: string | null;
  dernierPaiement?: string | null;
  joursRetard?: number;
  /** Cotisations échues non payées et somme due (tarif + pénalité par mois). */
  moisDus?: number;
  montantDu?: number;
};

export type MotoStats = {
  total?: number;
  totalMotos?: number;
  enRetard?: number;
  paiementsMois?: number;
  recettesMois?: number;
  recettesAnnee?: number;
  tauxPaiement?: number;
  penalitesEnCours?: number;
  montantEnRetard?: number;
};

export type MotoPaymentType = 'ADHESION' | 'COTISATION' | 'AMENDE_POLICE';

export type MotoPayment = {
  id: string;
  motoId: string;
  type?: MotoPaymentType;
  montant: number;
  reference?: string;
  statut: string;
  datePaiement?: string | null;
  mois?: string;
  numeroRecu?: string;
  modePaiement?: string;
  moto?: Moto | null;
  agent?: string;
};

export type CreateMotoPayload = {
  matricule: string;
  marque: string;
  modele: string;
  annee: number;
  couleur?: string;
  proprietaireId: string;
  conducteurId?: string;
  permis?: string;
  photo?: string;
  /** Année d'exercice à laquelle la moto est rattachée (par défaut : année en cours). */
  year?: number;
};

export type UpdateMotoPayload = Partial<CreateMotoPayload> & {
  statut?: string;
};

@Injectable({ providedIn: 'root' })
export class MotosApi {
  private readonly api = inject(ApiService);


  async pageMotos(params: { year?: number; page: number; limit: number; search?: string; etat?: string }): Promise<{ data: Moto[]; meta: PageMeta }> {
  return this.api.requestWithMeta<Moto[]>(`/motos?${pageQuery(params)}`) as Promise<{ data: Moto[]; meta: PageMeta }>;
}

  async pageMotoPayments(params: { year?: number; page: number; limit: number }): Promise<{ data: MotoPayment[]; meta: PageMeta }> {
  return this.api.requestWithMeta<MotoPayment[]>(`/motos/paiements?${pageQuery(params)}`) as Promise<{ data: MotoPayment[]; meta: PageMeta }>;
}

  async getMotosStats(year?: number): Promise<MotoStats> {
  const query = year ? `?year=${year}` : '';
  return this.api.request<MotoStats>(`/motos/statistiques${query}`);
}

  async getMotoConfiguration() {
  return this.api.request<{ droitAdhesion: number; tarifMensuel: number; penaliteRetard: number; amendePolice: number }>('/motos/configuration');
}

  /** Vrai si une autre moto (que `excludeId`) porte déjà ce matricule ou ce permis, sans tenir compte de la casse. */
  private async dejaPris(champ: 'matricule' | 'permis', valeur: string | undefined, excludeId?: string): Promise<boolean> {
    if (!valeur) return false;
    const cherche = valeur.toLowerCase();
    const motos = enListe(await this.api.request<ResultatListe<Moto>>(`/motos?search=${encodeURIComponent(valeur)}&limit=50`));
    return motos.some((m) => m[champ]?.toLowerCase() === cherche && m.id !== excludeId);
  }

  async validateMotoDuplicates(matricule: string, permis: string | undefined, excludeId?: string): Promise<{ matriculeExists: boolean; permisExists: boolean }> {
  const [matriculeExists, permisExists] = await Promise.all([
    this.dejaPris('matricule', matricule, excludeId),
    this.dejaPris('permis', permis, excludeId),
  ]);
  
  return { matriculeExists, permisExists };
}

  async createMoto(payload: CreateMotoPayload): Promise<Moto & { adhesion?: MotoPayment }> {
  return this.api.request<Moto & { adhesion?: MotoPayment }>('/motos', {
    method: 'POST',
    idempotent: true,
    body: payload,
  });
}

  async declarerChangement(id: string, payload: { type: 'proprietaire' | 'conducteur'; personneId: string; permis?: string; motif: string }): Promise<Moto> {
  return this.api.request<Moto>(`/motos/${id}/changements`, { method: 'POST', body: payload });
}

  async getHistorique(id: string): Promise<ChangementMoto[]> {
  return this.api.request<ChangementMoto[]>(`/motos/${id}/historique`);
}

  async updateMoto(id: string, payload: UpdateMotoPayload): Promise<Moto> {
  return this.api.request<Moto>(`/motos/${id}`, {
    method: 'PUT',
    body: payload,
  });
}

  async changeMotoDriver(id: string, payload: {
  conducteurId: string;
  permis: string;
}) {
  return this.api.request<Moto>(`/motos/${id}/changement-conducteur`, {
    method: 'POST',
    idempotent: true,
    body: payload,
  });
}

  /** Supprime une moto ; si elle a des paiements, le serveur la retire seulement et garde ses reçus. */
  async deleteMoto(id: string): Promise<string> {
  const result = await this.api.request<{ message: string; retiree: boolean }>(`/motos/${id}`, { method: 'DELETE' });
  return result.message;
  }

    async annulerMotoPayment(id: string, motif: string): Promise<unknown> {
  return this.api.request(`/motos/paiements/${id}/annuler`, { method: 'POST', body: { motif } });
}

  async createMotoPayment(payload: { motoId: string; type?: 'COTISATION' | 'AMENDE_POLICE'; reference?: string; modePaiement?: string }) {
  return this.api.request<MotoPayment>('/motos/paiements', {
    method: 'POST',
    idempotent: true,
    body: payload,
  });
}
}
