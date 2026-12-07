/** Formats d'affichage communs (français, Sénégal). */

/** Nombre avec séparateur de milliers français : 1500 → « 1 500 ». */
export const nombreFr = (value: number): string => new Intl.NumberFormat('fr-FR').format(value);

/** Date courte française : « 07/12/2026 ». */
export const dateFr = (value: string | number | Date): string => new Date(value).toLocaleDateString('fr-FR');

/** Jour en cours au format AAAA-MM-JJ, en UTC comme les journées de caisse du serveur (heure du Sénégal). */
export const aujourdhuiIso = (): string => new Date().toISOString().slice(0, 10);
