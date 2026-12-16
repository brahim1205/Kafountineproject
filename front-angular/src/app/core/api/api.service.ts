import { HttpClient, HttpErrorResponse, HttpHeaders, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, OperatorFunction, catchError, firstValueFrom, map, pipe, throwError } from 'rxjs';
import { ApiEnvelope, ApiError, Page, PageMeta, QueryParams } from './api.models';

/** `idempotent` ajoute une clé d'idempotence : un double clic ne crée pas deux enregistrements. */
export type RequestOptions = { method?: string; body?: unknown; idempotent?: boolean };

export const API_BASE_URL = '/api/v1';

function toParams(query?: QueryParams): HttpParams {
  let params = new HttpParams();
  Object.entries(query ?? {}).forEach(([key, value]) => {
    if (value !== undefined && value !== null && value !== '') params = params.set(key, String(value));
  });
  return params;
}

function toApiError(error: unknown): Error {
  if (!(error instanceof HttpErrorResponse)) return error instanceof Error ? error : new Error(String(error));
  if (error.status === 0) {
    return new Error("Impossible de se connecter au serveur. Veuillez vérifier que le backend est en cours d'exécution.");
  }
  return new ApiError(
    messageServeur(error.error) || `L'action a échoué côté serveur (code ${error.status}). Veuillez vérifier les informations saisies.`,
    error.status,
  );
}

/** Message du serveur, suivi des champs à corriger : « Données invalides : Numéro de téléphone invalide ». */
function messageServeur(corps: unknown): string | undefined {
  const { message, details } = (corps ?? {}) as { message?: string; details?: unknown };
  if (!message || !Array.isArray(details)) return message;
  const raisons = new Set(details.map((detail: { message?: string } | null) => detail?.message).filter(Boolean));
  return raisons.size ? `${message} : ${[...raisons].join(', ')}` : message;
}

/** Une erreur sur un téléchargement porte son corps en Blob : on le lit pour retrouver le message du serveur. */
async function avecCorpsLu(error: unknown): Promise<unknown> {
  if (!(error instanceof HttpErrorResponse) || !(error.error instanceof Blob)) return error;
  return new HttpErrorResponse({ error: jsonOuNull(await error.error.text()), status: error.status, statusText: error.statusText });
}

function jsonOuNull(texte: string): unknown {
  try {
    return JSON.parse(texte);
  } catch {
    return null;
  }
}

/** Ouvre l'enveloppe `{ success, data, meta }` et convertit l'erreur HTTP en message lisible. */
function deballer<T, R>(lire: (envelope: ApiEnvelope<T>) => R): OperatorFunction<ApiEnvelope<T>, R> {
  return pipe(
    map(lire),
    catchError((error) => throwError(() => toApiError(error))),
  );
}

function idempotence(idempotent?: boolean): HttpHeaders | undefined {
  return idempotent ? new HttpHeaders({ 'idempotency-key': crypto.randomUUID() }) : undefined;
}

const donnees = <T>(envelope: ApiEnvelope<T>): T => envelope.data;

/** Accès à l'API : déballe l'enveloppe `{ success, data, meta }` et normalise les erreurs. */
@Injectable({ providedIn: 'root' })
export class ApiService {
  private readonly http = inject(HttpClient);

  /** Appel générique renvoyant les données de l'enveloppe, pour les services métier. */
  request<T>(path: string, options: RequestOptions = {}): Promise<T> {
    return this.requestWithMeta<T>(path, options).then((result) => result.data);
  }

  requestWithMeta<T>(path: string, options: RequestOptions = {}): Promise<{ data: T; meta?: PageMeta }> {
    const { method = 'GET', body, idempotent } = options;
    return firstValueFrom(
      this.http
        .request<ApiEnvelope<T>>(method, `${API_BASE_URL}${path}`, { body, headers: idempotence(idempotent) })
        .pipe(deballer((envelope) => ({ data: envelope.data, meta: envelope.meta }))),
    );
  }

  /** Contenu texte d'un export du serveur (CSV), converti ensuite en PDF ou en Excel. */
  async text(path: string, options: RequestOptions = {}): Promise<string> {
    return (await this.blob(path, options)).text();
  }

  /** Télécharge un fichier produit par l'API (export CSV, sauvegarde…). */
  async download(path: string, filename: string): Promise<void> {
    const url = URL.createObjectURL(await this.blob(path));
    const link = document.createElement('a');
    link.href = url;
    link.download = filename;
    link.click();
    URL.revokeObjectURL(url);
  }

  private async blob(path: string, options: RequestOptions = {}): Promise<Blob> {
    const { method = 'GET', body } = options;
    try {
      return await firstValueFrom(this.http.request(method, `${API_BASE_URL}${path}`, { body, responseType: 'blob' }));
    } catch (error) {
      throw toApiError(await avecCorpsLu(error));
    }
  }

  get<T>(path: string, query?: QueryParams): Observable<T> {
    return this.http.get<ApiEnvelope<T>>(`${API_BASE_URL}${path}`, { params: toParams(query) }).pipe(deballer(donnees));
  }

  getPage<T>(path: string, query?: QueryParams): Observable<Page<T>> {
    return this.http.get<ApiEnvelope<T[]>>(`${API_BASE_URL}${path}`, { params: toParams(query) }).pipe(
      deballer((envelope) => ({
        data: envelope.data ?? [],
        meta: envelope.meta ?? { page: 1, limit: envelope.data?.length ?? 0, total: envelope.data?.length ?? 0 },
      })),
    );
  }

  post<T>(path: string, body: unknown = {}, options: { idempotent?: boolean } = {}): Observable<T> {
    return this.http.post<ApiEnvelope<T>>(`${API_BASE_URL}${path}`, body, { headers: idempotence(options.idempotent) }).pipe(deballer(donnees));
  }

  put<T>(path: string, body: unknown): Observable<T> {
    return this.http.put<ApiEnvelope<T>>(`${API_BASE_URL}${path}`, body).pipe(deballer(donnees));
  }

  patch<T>(path: string, body: unknown = {}): Observable<T> {
    return this.http.patch<ApiEnvelope<T>>(`${API_BASE_URL}${path}`, body).pipe(deballer(donnees));
  }

  delete<T = void>(path: string): Observable<T> {
    return this.http.delete<ApiEnvelope<T>>(`${API_BASE_URL}${path}`).pipe(deballer(donnees));
  }
}
