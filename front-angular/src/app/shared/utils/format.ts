/** Formats d'affichage communs (français, Sénégal). */

/** Nombre avec séparateur de milliers français : 1500 → « 1 500 ». */
export const nombreFr = (value: number): string => new Intl.NumberFormat('fr-FR').format(value);

/** Date courte française : « 07/12/2026 ». */
export const dateFr = (value: string | number | Date): string => new Date(value).toLocaleDateString('fr-FR');

/** Jour de graphique : « 2026-12-16 » → « mer. 16 ». Lu à midi pour ne pas changer de jour selon le fuseau. */
export const jourCourt = (iso: string): string => {
  const d = new Date(`${iso.slice(0, 10)}T12:00:00`);
  return Number.isNaN(d.getTime()) ? iso : d.toLocaleDateString('fr-FR', { weekday: 'short', day: 'numeric' });
};

/** Jour en cours au format AAAA-MM-JJ, en UTC comme les journées de caisse du serveur (heure du Sénégal). */
export const aujourdhuiIso = (): string => new Date().toISOString().slice(0, 10);
