/** Paramètres de requête d'une liste paginée : les valeurs absentes ou vides sont omises. */
export function pageQuery(params: Record<string, string | number | undefined>): string {
  const query = new URLSearchParams();
  Object.entries(params).forEach(([key, value]) => {
    if (value !== undefined && value !== '') query.set(key, String(value));
  });
  return query.toString();
}
