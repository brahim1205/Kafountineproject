import { Injectable, inject } from '@angular/core';
import { ApiService } from '../core/api/api.service';
import { CollectionApi } from '../core/api/collection-api';

export interface Pecheur {
  id: string;
  nom: string;
  prenom: string;
  telephone?: string;
  nin?: string;
  adresse?: string;
  statut: string;
  createdAt: string;
  updatedAt: string;
  embarcations?: Embarcation[];
  _count?: { commissions: number };
}

export interface Embarcation {
  id: string;
  nom: string;
  immatriculation: string;
  type: string;
  taille?: number;
  moteur?: string;
  statut: string;
  pecheurId?: string;
  pecheur?: Pecheur;
  createdAt: string;
  updatedAt: string;
}

export interface Commission {
  id: string;
  numero: string;
  poids: number;
  typePoisson: string;
  temperatura?: number;
  observations?: string;
  statut: string;
  date: string;
  createdAt: string;
  updatedAt: string;
  pecheurId: string;
  pecheur?: Pecheur;
}

export interface QuaiPecheStats {
  totalCommissions: number;
  totalPoids: number;
  commissionsEnAttente: number;
  totalPecheurs: number;
  totalEmbarcations: number;
}

export interface CamionFrigorifique {
  id: string;
  immatriculation: string;
  marque: string;
  modele?: string;
  capacite?: number;
  chauffeur?: string;
  telephone?: string;
  statut: string;
  createdAt: string;
  updatedAt: string;
  _count?: { expeditions: number };
}

/** Ticket qui trace la taxe de passage d'un camion (arrêté du 8 mai 2024, section VI). */
export interface ExpeditionPaiement {
  transactionId: string;
  numero: string;
  statut: string;
  montant: number;
  modePaiement: string;
  service: string;
  date: string;
  payeur: string;
  agent: string;
}

export interface Expedition {
  id: string;
  numero: string;
  date: string;
  poids: number;
  destination?: string;
  /** Montant saisi à la main avant la taxe par ticket : historique, sans valeur de recette. */
  montantSaisi?: number;
  paiement?: ExpeditionPaiement;
  statut: string;
  observations?: string;
  camionId: string;
  camion?: CamionFrigorifique;
  createdAt: string;
  updatedAt: string;
}

export type QuaiListParams = { year?: number; limit?: number };

export type QuaiPageParams = { year?: number; page: number; limit: number; search?: string; statut?: string };

export type PecheurCreation = { nom: string; prenom: string; telephone?: string; nin?: string; adresse?: string };
export type EmbarcationCreation = { nom: string; immatriculation: string; type: string; taille?: number; moteur?: string; pecheurId?: string };
export type CommissionCreation = { pecheurId: string; poids: number; typePoisson: string; temperatura?: number; observations?: string };
export type CamionCreation = { immatriculation: string; marque: string; modele?: string; capacite?: number; chauffeur?: string; telephone?: string };
export type ExpeditionCreation = { camionId: string; poids: number; destination?: string; observations?: string };

/** Une modification peut aussi changer le statut. */
type Modification<C> = Partial<C> & { statut?: string };

@Injectable({ providedIn: 'root' })
export class QuaiPecheApi {
  private readonly api = inject(ApiService);

  readonly pecheurs = new CollectionApi<Pecheur, PecheurCreation, Modification<PecheurCreation>>(this.api, '/quai-peche/pecheurs');
  readonly embarcations = new CollectionApi<Embarcation, EmbarcationCreation, Modification<EmbarcationCreation>>(this.api, '/quai-peche/embarcations');
  readonly commissions = new CollectionApi<Commission, CommissionCreation, Modification<Omit<CommissionCreation, 'pecheurId'>>>(this.api, '/quai-peche/commissions');
  readonly camions = new CollectionApi<CamionFrigorifique, CamionCreation, Modification<CamionCreation>>(this.api, '/quai-peche/camions');
  readonly expeditions = new CollectionApi<Expedition, ExpeditionCreation, Modification<Omit<ExpeditionCreation, 'camionId'>>>(this.api, '/quai-peche/expeditions');

  validateCommission(id: string): Promise<Commission> {
    return this.commissions.modifier(id, { statut: 'VALIDEE' });
  }

  getQuaiPecheStats(year?: number): Promise<QuaiPecheStats> {
    return this.api.request<QuaiPecheStats>(`/quai-peche/statistiques${year ? `?year=${year}` : ''}`);
  }

  /** Enregistre la taxe de passage : le serveur calcule le tarif de l'arrêté et crée le ticket. */
  payerExpedition(id: string, payload: { contribuableId: string; modePaiement: string }): Promise<Expedition> {
    return this.api.request<Expedition>(`/quai-peche/expeditions/${id}/paiement`, { method: 'POST', idempotent: true, body: payload });
  }
}
