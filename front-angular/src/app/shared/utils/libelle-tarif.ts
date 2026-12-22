/**
 * Libellés du catalogue des tarifs avec leurs accents, pour l'affichage seulement.
 *
 * Les noms enregistrés en base (« Taxe ordures menageres - Hotel ») restent tels quels : les recettes
 * gardent ce nom en texte et le code métier reconnaît certains tarifs par lui. On corrige donc mot par
 * mot au moment d'afficher, sans jamais renvoyer le libellé accentué au serveur.
 */
const MOTS: Record<string, string> = {
  a: 'à',
  activites: 'activités',
  adhesion: 'adhésion',
  agrement: 'agrément',
  beaute: 'beauté',
  cafeteria: 'cafétéria',
  cafeteriat: 'cafétéria',
  categorie: 'catégorie',
  celebration: 'célébration',
  celibat: 'célibat',
  ceremonie: 'cérémonie',
  ceremonies: 'cérémonies',
  charge: 'chargé',
  chargee: 'chargée',
  cloture: 'clôturé',
  conformite: 'conformité',
  debits: 'débits',
  deces: 'décès',
  demolition: 'démolition',
  depositaires: 'dépositaires',
  depot: 'dépôt',
  discotheque: 'discothèque',
  djembe: 'djembé',
  electricite: 'électricité',
  entree: 'entrée',
  etalage: 'étalage',
  etalages: 'étalages',
  etals: 'étals',
  etat: 'état',
  etranger: 'étranger',
  evenement: 'événement',
  foncieres: 'foncières',
  general: 'général',
  hotel: 'hôtel',
  iles: 'îles',
  individualite: 'individualité',
  legalisation: 'légalisation',
  levee: 'levée',
  litterale: 'littérale',
  marche: 'marché',
  mecanique: 'mécanique',
  menageres: 'ménagères',
  motorise: 'motorisé',
  operation: 'opération',
  pasteque: 'pastèque',
  pecheurs: 'pêcheurs',
  perimetre: 'périmètre',
  prive: 'privé',
  publicite: 'publicité',
  reception: 'réception',
  reglementation: 'réglementation',
  reparation: 'réparation',
  residence: 'résidence',
  roniers: 'rôniers',
  seance: 'séance',
  sedentaires: 'sédentaires',
  senegal: 'sénégal',
  senegalais: 'sénégalais',
  soiree: 'soirée',
  tele: 'télé',
  tete: 'tête',
  theatre: 'théâtre',
  traversee: 'traversée',
  traversees: 'traversées',
  unite: 'unité',
  vehicule: 'véhicule',
  vehicules: 'véhicules',
  velo: 'vélo',
  video: 'vidéo',
};

const majuscule = (mot: string): string => mot.charAt(0).toLocaleUpperCase('fr-FR') + mot.slice(1);

/** « Taxe ordures menageres - Kafountine 1ere categorie » → « Taxe ordures ménagères - Kafountine 1re catégorie ». */
export const libelleTarif = (texte: string | null | undefined): string => {
  if (!texte) return texte ?? '';
  return texte
    .replace(/(\d)ere\b/g, '$1re')
    .replace(/(\d)eme\b/g, '$1e')
    .replace(/[A-Za-z]+/g, (mot) => {
      const corrige = MOTS[mot.toLowerCase()];
      if (!corrige) return mot;
      if (mot === mot.toUpperCase() && mot.length > 1) return corrige.toLocaleUpperCase('fr-FR');
      return mot.charAt(0) === mot.charAt(0).toUpperCase() ? majuscule(corrige) : corrige;
    });
};
