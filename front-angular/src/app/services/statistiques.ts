import { Injectable, inject } from '@angular/core';
import { ApiService } from '../core/api/api.service';
import { type Contribuable } from './contribuables';

export interface Agent {
  nom: string;
  prenom: string;
}

export interface TransactionRecente {
  id: string;
  numero: string;
  montant: number;
  type?: string;
  categorie?: string;
  service?: string;
  statut?: string;
  createdAt?: string;
  contribuableNom?: string;
  agent?: Agent;
  contribuable?: Contribuable;
}

export interface TopAgent {
  nom: string;
  prenom?: string;
  initiale?: string;
  collecte: number;
  transactions: number;
}

export interface EvolutionJour {
  jour: string;
  montant: number;
}

export interface GlobalStats {
  totalContribuables: number;
  totalRecettes: number;
  totalFormations: number;
  transactionsAujourdhui: number;
  transactionsSemaine?: number;
  recettesParSource?: { source: string; montant: number; nombre: number }[];
  transactionsMois: number;
  recettesAujourdhui: number;
  recettesMois: number;
  tauxRecouvrement: number;
  totalTransactions?: number;
  totalUsers?: number;
  totalAdmins?: number;
  totalAgents?: number;
  /** Nombre de comptes par rôle serveur (ADMIN, AGENT, REGISSEUR…). */
  utilisateursParRole?: Record<string, number>;
  alertes?: Array<{
    message: string;
    type?: string;
    timestamp?: string;
  }>;
  stats: {
    motos: {
      total: number;
      enRetard: number;
    };
    marche: {
      total: number;
      occupees: number;
    };
    etatCivil: {
      enAttente: number;
    };
    urbanisme: {
      enAttente: number;
    };
    budget: {
      enAttente: number;
    };
    quaiPeche: {
      enAttente: number;
    };
    validations: {
      total: number;
    };
  };
  categories: Array<{
    categorie: string;
    nombre: number;
    montant: number;
  }>;
  transactionsRecentes?: TransactionRecente[];
  topAgents?: Array<{
    nom: string;
    prenom?: string;
    initiale?: string;
    collecte: number;
    transactions: number;
  }>;
  evolutionSemaine?: Array<{
    jour: string;
    montant: number;
    transactions: number;
  }>;
  evolutionMensuelle?: Array<{
    mois: string;
    montant: number;
    transactions: number;
  }>;
}

@Injectable({ providedIn: 'root' })
export class StatistiquesApi {
  private readonly api = inject(ApiService);

  async getGlobalStats(year?: number): Promise<GlobalStats> {
  const query = year ? `?year=${year}` : '';
  return this.api.request<GlobalStats>(`/dashboard/statistiques${query}`);
}
}
