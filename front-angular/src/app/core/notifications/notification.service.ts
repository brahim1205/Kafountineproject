import { Injectable, inject, signal } from '@angular/core';
import { Observable, catchError, of } from 'rxjs';
import { API_BASE_URL, ApiService } from '../api/api.service';

/** Délai avant de rouvrir le flux après une coupure définitive (session expirée, serveur redémarré). */
const REPRISE_MS = 30_000;

export interface AppNotification {
  id: string;
  userId: string;
  type: string;
  titre: string;
  message: string;
  montant?: number | null;
  contribuable?: string | null;
  agent?: string | null;
  lu: boolean;
  timestamp: string;
}

@Injectable({ providedIn: 'root' })
export class NotificationService {
  private readonly api = inject(ApiService);
  /** Change à chaque notification signalée par le serveur : la cloche et le panneau se rechargent. */
  readonly arrivees = signal(0);

  /**
   * Écoute le flux en temps réel du serveur (Server-Sent Events). Le navigateur rouvre seul une connexion coupée ;
   * refusée (jeton expiré), elle est rouverte plus tard, après un appel à l'API qui renouvelle la session.
   * Renvoie la fonction qui ferme le flux.
   */
  ecouter(): () => void {
    if (typeof EventSource === 'undefined') return () => {};
    let source: EventSource | null = null;
    let reprise: ReturnType<typeof setTimeout> | undefined;
    const ouvrir = () => {
      source = new EventSource(`${API_BASE_URL}/notifications/flux`, { withCredentials: true });
      source.addEventListener('notification', () => this.arrivees.update((n) => n + 1));
      source.onerror = () => {
        if (source?.readyState !== EventSource.CLOSED) return;
        reprise = setTimeout(() => this.api.get('/auth/me').pipe(catchError(() => of(null))).subscribe(() => ouvrir()), REPRISE_MS);
      };
    };
    ouvrir();
    return () => {
      clearTimeout(reprise);
      source?.close();
    };
  }

  list(year: number): Observable<AppNotification[]> {
    return this.api.get<AppNotification[]>('/notifications', { year }).pipe(catchError(() => of([])));
  }

  markRead(id: string): Observable<unknown> {
    return this.api.patch(`/notifications/${id}/read`);
  }

  markAllRead(): Observable<unknown> {
    return this.api.patch('/notifications/read-all');
  }
}
