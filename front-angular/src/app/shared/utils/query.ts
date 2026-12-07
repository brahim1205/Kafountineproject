/** Paramètres de requête d'une liste paginée : les valeurs absentes ou vides sont omises. */
export function pageQuery(params: Record<string, string | number | undefined>): string {
  const query = new URLSearchParams();
  Object.entries(params).forEach(([key, value]) => {
    if (value !== undefined && value !== '') query.set(key, String(value));
  });
  return query.toString();
}

/** Le chemin suivi de ses paramètres de requête, sans `?` quand il n'y en a aucun. */
export function avecQuery(chemin: string, params: Record<string, string | number | undefined> = {}): string {
  const query = pageQuery(params);
  return query ? `${chemin}?${query}` : chemin;
}
