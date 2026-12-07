import { Injectable, inject } from '@angular/core';
import { ApiService } from '../core/api/api.service';
import { avecQuery } from '../shared/utils/query';


export interface AuditLog {
  id: string;
  date: string;
  time: string;
  timestamp: string;
  user: string;
  role: string;
  action: string;
  module: string;
  details: string;
  status: 'success' | 'warning' | 'error';
  ipAddress?: string;
}

export interface AuditStats {
  total: number;
  success: number;
  warning: number;
  error: number;
}

export interface AuditResponse {
  logs: AuditLog[];
  stats: AuditStats;
  pagination?: {
    page: number;
    limit: number;
    total: number;
    totalPages: number;
  };
}

@Injectable({ providedIn: 'root' })
export class AuditApi {
  private readonly api = inject(ApiService);


  async getAuditLogs(params?: {
  year?: number;
  search?: string;
  module?: string;
  statut?: string;
  page?: number;
  limit?: number;
}): Promise<AuditResponse> {
  return this.api.request<AuditResponse>(avecQuery('/audit', { ...params, year: params?.year || undefined, page: params?.page || undefined, limit: params?.limit || undefined }));
}

  /** Journal d'audit de l'année, en CSV. */
  exportAuditLogs(year: number): Promise<string> {
    return this.api.text('/audit/export', { method: 'POST', body: { year } });
  }
}
