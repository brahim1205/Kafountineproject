/** Réponse de liste : un tableau, ou un objet qui le porte dans `data`. */
export type ResultatListe<T> = T[] | { data?: T[] } | null | undefined;

/** Le tableau d'une réponse de liste, vide si la réponse n'en porte pas. */
export function enListe<T>(resultat: ResultatListe<T>): T[] {
  if (Array.isArray(resultat)) return resultat;
  return Array.isArray(resultat?.data) ? resultat.data : [];
}
