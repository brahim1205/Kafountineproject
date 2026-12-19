/**
 * Données de démonstration pour tous les tableaux de bord : l'année en cours jusqu'à aujourd'hui, et l'année précédente.
 * Tout est fictif. Les montants suivent les tarifs de la commune et les clôtures de caisse correspondent aux reçus.
 *
 * À lancer par `make demo`. Le script VIDE puis remplit la base : il refuse donc toute base autre que
 * « kafountine_demo » sur cet ordinateur.
 */
import { randomUUID } from 'node:crypto';
import bcrypt from 'bcryptjs';
import { PrismaClient } from '@prisma/client';
import type { Prisma } from '@prisma/client';
import { MUNICIPAL_TARIFFS } from './municipalTariffs';

const cible = new URL(process.env.DATABASE_URL ?? 'postgresql://absente/absente');
if (process.env.NODE_ENV === 'production' || !['127.0.0.1', 'localhost'].includes(cible.hostname) || cible.pathname !== '/kafountine_demo') {
  throw new Error('Refusé : ces données fictives ne vont que dans la base locale « kafountine_demo » (make demo).');
}
const prisma = new PrismaClient();

// ─── Hasard reproductible ────────────────────────────────────────────────────
let graine = 20260101;
const alea = () => {
  graine = (graine * 1664525 + 1013904223) % 4294967296;
  return graine / 4294967296;
};
const entre = (min: number, max: number) => min + Math.floor(alea() * (max - min + 1));
const choix = <T>(liste: readonly T[]): T => liste[Math.floor(alea() * liste.length)];
const chance = (p: number) => alea() < p;

// ─── Dates (UTC, comme l'application) ────────────────────────────────────────
const maintenant = new Date();
const annee = maintenant.getUTCFullYear();
const JOUR = 86_400_000;
const cle = (d: Date) => d.toISOString().slice(0, 10);
const aujourdhui = cle(maintenant);
/** Heure de guichet au hasard (8 h à 17 h) ; aujourd'hui, jamais dans le futur. */
function heure(jour: Date): Date {
  const ouverture = jour.getTime() + 8 * 3_600_000;
  const d = new Date(ouverture + entre(0, 9 * 3600) * 1000);
  if (d <= maintenant) return d;
  const debut = ouverture < maintenant.getTime() ? ouverture : jour.getTime();
  return new Date(debut + Math.floor(alea() * Math.max(1, maintenant.getTime() - debut)));
}
const MOIS = ['Janvier', 'Février', 'Mars', 'Avril', 'Mai', 'Juin', 'Juillet', 'Août', 'Septembre', 'Octobre', 'Novembre', 'Décembre'];
/** Activité du mois : forte en saison sèche (pêche, tourisme), faible en hivernage. */
const SAISON = [1.2, 1.25, 1.2, 1.1, 1, 0.8, 0.7, 0.65, 0.75, 0.95, 1.1, 1.25];

const tarif = (categorie: string, service: string): number => {
  const t = MUNICIPAL_TARIFFS.find((c) => c.category.id === categorie)?.services.find((s) => s.nom === service)?.tarif;
  if (!t) throw new Error(`Tarif introuvable : ${categorie} / ${service}`);
  return t;
};
const mode = () => (chance(0.28) ? 'MOBILE_MONEY' : 'ESPECE');

const NOMS = ['Diatta', 'Sané', 'Badji', 'Coly', 'Sambou', 'Diédhiou', 'Mané', 'Goudiaby', 'Bodian', 'Sonko', 'Diallo', 'Ndiaye', 'Camara', 'Touré', 'Faye', 'Sow', 'Cissé', 'Demba', 'Manga', 'Tendeng'];
const HOMMES = ['Lamine', 'Ousmane', 'Ibrahima', 'Moussa', 'Abdoulaye', 'Pape', 'Mamadou', 'Seydou', 'Bakary', 'Malang', 'Youssouf', 'Alioune'];
const FEMMES = ['Awa', 'Fatou', 'Mariama', 'Aminata', 'Khady', 'Binta', 'Aïssatou', 'Ndeye', 'Rokhaya', 'Sira', 'Marie', 'Coumba'];
const QUARTIERS = ['Escale', 'Quartier Pêcheur', 'Diannah', 'Abéné', 'Albadar', 'Colomba', 'Kabar', 'Niafrang'];
const METIERS = ['Commerçante', 'Pêcheur', 'Conducteur de moto', 'Couturier', 'Restauratrice', 'Maçon', 'Menuisier', 'Mareyeuse', 'Enseignant', 'Agriculteur', 'Hôtelier', 'Mécanicien'];

async function parLots<T>(lignes: T[], ecrire: (lot: T[]) => Promise<unknown>) {
  for (let i = 0; i < lignes.length; i += 1000) await ecrire(lignes.slice(i, i + 1000));
}

async function main() {
  const motDePasse = process.env.SEED_DEFAULT_PASSWORD;
  if (!motDePasse) throw new Error('SEED_DEFAULT_PASSWORD est requis.');

  await prisma.$executeRawUnsafe(`TRUNCATE "CashClosure","ShippingExpedition","RefrigeratedTruck","FishCommission","FishingBoat","Fisherman",
    "YouthEnrollment","YouthProfile","TrainingProgram","MotoPayment","MotoHolderChange","MotoRegistration","MarketPayment","MarketPlace",
    "UrbanismeCase","EtatCivilRequest","BudgetRequest","BudgetLine","AuditLog","Incident","AppNotification","Transaction","Contribuable",
    "NumeroCounter","IdempotencyKey","User" CASCADE`);

  // ─── Équipe ────────────────────────────────────────────────────────────────
  const password = await bcrypt.hash(motDePasse, 10);
  const compte = (email: string, prenom: string, nom: string, role: string) => ({
    id: randomUUID(), email: `${email}@kafountine.gouv.sn`, password, prenom, nom, role, isActive: true,
    lastLogin: new Date(maintenant.getTime() - entre(1, 40) * 3_600_000), createdAt: new Date(Date.UTC(annee - 1, 0, 5)),
  });
  const superAdmin = compte('superadmin', 'Ousmane', 'Ndiaye', 'SUPER_ADMIN');
  const admin = compte('admin', 'Mamadou', 'Diallo', 'ADMIN');
  const regisseur = compte('regisseur', 'Lamine', 'Coly', 'REGISSEUR');
  const agents = [compte('agent', 'Fatou', 'Sarr', 'AGENT'), compte('agent2', 'Bakary', 'Diatta', 'AGENT'), compte('agent3', 'Khady', 'Mané', 'AGENT'), compte('agent4', 'Seydou', 'Badji', 'AGENT')];
  const finances = compte('finances', 'Aminata', 'Diop', 'SERVICE_FINANCES');
  const quais = [compte('quaipeche', 'Moussa', 'Fall', 'QUAI_PECHE'), compte('quaipeche2', 'Malang', 'Sonko', 'QUAI_PECHE')];
  const civil = compte('etatcivil', 'Awa', 'Sarr', 'ETAT_CIVIL');
  type Compte = typeof admin;
  await prisma.user.createMany({ data: [superAdmin, admin, regisseur, ...agents, finances, ...quais, civil] });

  // ─── Contribuables ─────────────────────────────────────────────────────────
  const ouverture = Date.UTC(annee - 1, 0, 2);
  const contribuables = Array.from({ length: 320 }, (_, i) => {
    const cree = new Date(ouverture + alea() * (maintenant.getTime() - ouverture));
    return {
      id: randomUUID(), nin: i % 6 === 0 ? null : `1${entre(100, 999)}19${entre(60, 99)}${String(i).padStart(5, '0')}`,
      nom: choix(NOMS), prenom: choix(i % 2 ? HOMMES : FEMMES), dateNaiss: new Date(Date.UTC(entre(1960, 2003), entre(0, 11), entre(1, 28))),
      lieuNaiss: choix(['Kafountine', 'Ziguinchor', 'Bignona', 'Abéné', 'Dakar']), adresse: choix(QUARTIERS),
      telephone: `77${String(1_000_000 + i * 7919).slice(-7)}`, profession: choix(METIERS), zone: choix(QUARTIERS),
      typeContribuable: chance(0.12) ? 'ENTREPRISE' : 'PARTICULIER', montantImpot: entre(2, 40) * 1000, createdAt: cree, updatedAt: cree,
    };
  });
  await prisma.contribuable.createMany({ data: contribuables });
  const personne = () => choix(contribuables).id;

  // Reçus par agent et par jour : les clôtures de caisse sont calculées dessus.
  const caisse = new Map<string, { agent: Compte; jour: string; montant: number; nombre: number }>();
  const encaisser = (agent: Compte, date: Date, montant: number) => {
    const k = `${agent.id}|${cle(date)}`;
    const c = caisse.get(k) ?? { agent, jour: cle(date), montant: 0, nombre: 0 };
    c.montant += montant;
    c.nombre += 1;
    caisse.set(k, c);
  };

  const tickets: (Prisma.TransactionCreateManyInput & { createdAt: Date })[] = [];
  const actes: (Prisma.EtatCivilRequestCreateManyInput & { createdAt: Date })[] = [];
  const commissions: (Prisma.FishCommissionCreateManyInput & { createdAt: Date })[] = [];
  const expeditions: (Prisma.ShippingExpeditionCreateManyInput & { createdAt: Date })[] = [];

  const ticket = (agent: Compte, date: Date, categorie: string, service: string, quantite: number, annulable = true) => {
    const annule = annulable && chance(0.015);
    const unitaire = tarif(categorie, service);
    const id = randomUUID();
    tickets.push({
      id, numero: '', contribuableId: personne(), agentId: agent.id, categorie, service, quantite, tarifUnitaire: unitaire, montant: unitaire * quantite,
      modePaiement: mode(), statut: annule ? 'ANNULE' : 'PAYE', date, year: date.getUTCFullYear(), createdAt: date, updatedAt: date,
    });
    if (!annule) encaisser(agent, date, unitaire * quantite);
    return id;
  };

  // ─── Quai de pêche : pêcheurs, pirogues, camions ───────────────────────────
  const pecheurs: { id: string; nom: string; prenom: string; telephone: string; adresse: string; statut: string; year: number; createdAt: Date }[] = [];
  const pirogues: Prisma.FishingBoatCreateManyInput[] = [];
  for (const year of [annee - 1, annee]) {
    for (let i = 0; i < (year === annee ? 46 : 31); i++) {
      const id = randomUUID();
      const createdAt = new Date(Date.UTC(year, 0, 1, 9, i));
      pecheurs.push({ id, nom: choix(NOMS), prenom: choix(HOMMES), telephone: `70${entre(1_000_000, 9_999_999)}`, adresse: choix(QUARTIERS), statut: chance(0.93) ? 'ACTIF' : 'INACTIF', year, createdAt });
      if (chance(0.75)) {
        pirogues.push({
          id: randomUUID(), nom: choix(['Teranga', 'Yaye Khady', 'Touba Darou', 'Kaïra', 'Aline Sitoé', 'Le Courage', 'Bonne Mère', 'Casamance']),
          immatriculation: `ZG-${year % 100}-${String(i + 1).padStart(3, '0')}`, type: 'Pirogue', taille: entre(8, 22), moteur: choix(['Yamaha 40', 'Yamaha 60', 'Suzuki 40']), pecheurId: id, year, createdAt,
        });
      }
    }
  }
  const camions = Array.from({ length: 14 }, (_, i) => ({
    id: randomUUID(), immatriculation: `DK-${entre(1000, 9999)}-B${String.fromCharCode(65 + i)}`, marque: choix(['Isuzu', 'Mercedes', 'Renault']),
    capacite: choix([1000, 5000, 8000, 15000, 22000]), chauffeur: `${choix(HOMMES)} ${choix(NOMS)}`, telephone: `76${entre(1_000_000, 9_999_999)}`, year: i < 5 ? annee - 1 : annee,
  }));

  // ─── Activité jour par jour : [catégorie, service, fréquence, quantités] ────
  const SERVICES: [string, string, number, [number, number]][] = [
    ['marche', 'Etals - Petit etalage', 24, [10, 60]], ['marche', 'Etals - Grand etalage', 16, [5, 35]], ['marche', 'Etals - Marchand ambulant', 8, [5, 25]],
    ['marche', 'Commerces sedentaires - Boutique', 9, [1, 3]], ['marche', 'Commerces sedentaires - Petite cantine', 5, [1, 2]], ['marche', 'Ateliers artisanaux - Restaurant', 4, [1, 2]],
    ['marche', 'Ateliers artisanaux - Menuiserie', 3, [1, 2]], ['marche', 'Ateliers artisanaux - Couture', 5, [1, 3]], ['marche', 'Abattoirs - Petit ruminant', 6, [1, 12]],
    ['marche', 'Taxe ordures menageres - Hotel', 3, [1, 3]], ['marche', 'Taxe ordures menageres - Boutique simple', 8, [1, 3]],
    ['stationnement-transport', 'Transport sable - Camion 8 m3', 5, [1, 6]], ['stationnement-transport', 'Transport gravillon - Camion 16 m3', 3, [1, 4]],
    ['urbanisme-habitat', "Affectations - Autorisation d'occuper", 2, [1, 1]], ['urbanisme-habitat', 'Affectations - Frais bornage (Nationaux)', 1, [1, 1]],
  ];
  const ACTES: [string, number, number][] = [
    ['Extrait de naissance', 300, 40], ['Bulletin de naissance', 500, 15], ['Copie littérale de naissance', 500, 10], ['Certificat de résidence', 500, 14],
    ['Extrait de mariage', 500, 7], ['Certificat de célibat', 500, 5], ['Extrait de décès', 500, 5], ['Célébration de mariage (couple sénégalais)', 5000, 3],
  ];
  /** Tirage pondéré par la fréquence, en troisième position. */
  const tirer = <T extends [unknown, unknown, number, ...unknown[]]>(liste: T[]): T => {
    let r = alea() * liste.reduce((s, x) => s + x[2], 0);
    return liste.find((x) => (r -= x[2]) < 0) ?? liste[0];
  };

  for (let t = ouverture; t <= maintenant.getTime(); t += JOUR) {
    const jour = new Date(t);
    const year = jour.getUTCFullYear();
    const semaine = jour.getUTCDay();
    const ceJour = cle(jour) === aujourdhui;
    const age = (maintenant.getTime() - t) / JOUR;
    const force = SAISON[jour.getUTCMonth()] * (year === annee ? 1.15 : 0.95) * (semaine === 0 ? 0.35 : semaine === 6 ? 0.75 : 1);

    agents.forEach((agent, i) => {
      if (!ceJour && chance(0.07)) return; // congé, maladie
      const n = Math.max(ceJour ? 4 : 0, Math.round((4.2 - i * 0.6) * force + entre(-1, 1)));
      for (let k = 0; k < n; k++) {
        const [categorie, service, , [min, max]] = tirer(SERVICES);
        ticket(agent, heure(jour), categorie, service, entre(min, max));
      }
    });
    quais.forEach((agent, i) => {
      for (let k = 0; k < Math.max(ceJour ? 2 : 0, Math.round((2.4 - i) * force)); k++) {
        const [c, s] = choix([['marche', 'Etals - Poissonnerie (etalage)'], ['stationnement-transport', 'Transport poisson - Moto chargeant poisson']]);
        ticket(agent, heure(jour), c, s, entre(4, 25));
      }
    });

    if (ceJour || (semaine !== 0 && semaine !== 6)) {
      for (let k = 0; k < Math.max(ceJour ? 5 : 0, Math.round(3.6 * force + entre(-1, 1))); k++) {
        const [typeDocument, prix] = tirer(ACTES);
        const exemplaires = prix >= 5000 ? 1 : entre(1, 3);
        const date = heure(jour);
        const statut = age < 4 && chance(0.45) ? 'EN_ATTENTE' : chance(0.04) ? 'REJETEE' : 'DELIVREE';
        const delivre = statut === 'DELIVREE';
        actes.push({
          id: randomUUID(), numero: '', contribuableId: personne(), agentId: civil.id, typeDocument, exemplaires, montant: prix * exemplaires, statut,
          observations: statut === 'REJETEE' ? 'Registre introuvable pour cette année' : null, year, modePaiement: mode(),
          encaisseLe: delivre ? date : null, encaissePar: delivre ? civil.id : null, createdAt: date, updatedAt: date,
        });
        if (delivre) encaisser(civil, date, prix * exemplaires);
      }
    }

    const desPecheurs = pecheurs.filter((p) => p.year === year);
    for (let k = 0; k < Math.max(ceJour ? 2 : 0, Math.round(1.5 * force + entre(-1, 1))); k++) {
      const date = heure(jour);
      commissions.push({
        id: randomUUID(), numero: '', poids: entre(60, 900), typePoisson: choix(['Thiof', 'Maquereau', 'Sardinelle', 'Capitaine', 'Sole', 'Barracuda']), temperatura: entre(0, 4),
        statut: age < 3 ? 'ENREGISTREE' : 'VALIDEE', date, pecheurId: choix(desPecheurs).id, year, createdAt: date, updatedAt: date,
      });
    }
    if (semaine !== 0 && chance(0.45 * force)) {
      const camion = choix(camions.filter((c) => c.year <= year));
      const date = heure(jour);
      const tonnes = camion.capacite / 1000;
      const tranche = tonnes <= 1 ? '0-1 tonne' : tonnes <= 10 ? '1-10 tonnes' : tonnes <= 20 ? '10-20 tonnes' : '+20 tonnes';
      const transactionId = ticket(choix(quais), date, 'stationnement-transport', `Camions frigorifiques charge - ${tranche}`, 1, false);
      expeditions.push({
        id: randomUUID(), numero: '', date, poids: Math.round(camion.capacite * (0.6 + alea() * 0.4)), destination: choix(['Dakar', 'Ziguinchor', 'Banjul', 'Kaolack']),
        statut: age < 2 ? 'EN_COURS' : 'LIVREE', camionId: camion.id, transactionId, year, createdAt: date, updatedAt: date,
      });
    }
  }

  // ─── Marché : places et loyers mensuels ────────────────────────────────────
  const TYPES: [string, string, string[]][] = [
    ['Boutique', 'Commerces sedentaires - Boutique', ['Alimentation', 'Textile', 'Quincaillerie']], ['Cantine', 'Commerces sedentaires - Petite cantine', ['Téléphonie', 'Cosmétiques']],
    ['Grande cantine', 'Commerces sedentaires - Grande cantine', ['Grossiste', 'Électroménager']], ['Atelier', 'Ateliers artisanaux - Couture', ['Couture', 'Coiffure']],
  ];
  const places: Prisma.MarketPlaceCreateManyInput[] = [];
  const loyers: (Prisma.MarketPaymentCreateManyInput & { createdAt: Date })[] = [];
  for (let i = 0; i < 64; i++) {
    const [type, service, activites] = TYPES[i % TYPES.length];
    const prix = tarif('marche', service);
    const occupe = i % 7 !== 3;
    const mauvaisPayeur = i % 11 === 5;
    const occupant = choix(contribuables);
    const activite = choix(activites);
    const attribution = new Date(Date.UTC(annee - 1, i % 9, entre(2, 25)));
    const bloc = 'ABCD'[Math.floor(i / 16)];
    for (const year of [annee - 1, annee]) {
      const id = randomUUID();
      places.push({
        id, numeroPlace: `${bloc}-${String((i % 16) + 1).padStart(2, '0')}`, type, zone: `Bloc ${bloc}`, occupantId: occupe ? occupant.id : null, activite: occupe ? activite : null,
        telephone: occupe ? occupant.telephone : null, dateAttribution: occupe ? attribution : null, tarif: prix, periode: 'mois', statut: occupe ? 'OCCUPEE' : 'LIBRE', year, createdAt: new Date(Date.UTC(year, 0, 1)),
      });
      if (!occupe) continue;
      for (let m = year === annee ? 0 : attribution.getUTCMonth(); m < 12 && Date.UTC(year, m, 1) <= maintenant.getTime(); m++) {
        const debut = Date.UTC(year, m, 1);
        const courant = year === annee && m === maintenant.getUTCMonth();
        const impaye = (courant && chance(0.35)) || (mauvaisPayeur && Date.UTC(year, m + 4, 1) > maintenant.getTime());
        const date = heure(new Date(Math.min(debut + entre(0, 20) * JOUR, Date.parse(aujourdhui))));
        const agent = choix(agents);
        loyers.push({
          id: randomUUID(), placeId: id, montant: prix, periode: `${MOIS[m]} ${year}`, statut: impaye ? (courant ? 'EN_ATTENTE' : 'RETARD') : 'PAYE', datePaiement: impaye ? null : date,
          year, agentId: impaye ? null : agent.id, numeroRecu: null, modePaiement: mode(), createdAt: impaye ? new Date(debut) : date, updatedAt: date,
        });
        if (!impaye) encaisser(agent, date, prix);
      }
    }
  }

  // ─── Motos : adhésion puis cotisation, due le 10 du mois suivant ───────────
  const motos: Prisma.MotoRegistrationCreateManyInput[] = [];
  const paiements: (Prisma.MotoPaymentCreateManyInput & { createdAt: Date })[] = [];
  /** Le 10 à minuit moins une milliseconde, `mois` mois après celui de la date. */
  const echeanceApres = (d: Date, mois: number) => new Date(Date.UTC(d.getUTCFullYear(), d.getUTCMonth() + mois, 10, 23, 59, 59, 999));
  const prochaine = echeanceApres(maintenant, maintenant.getUTCDate() > 10 ? 1 : 0);
  for (let i = 0; i < 118; i++) {
    const id = randomUUID();
    const year = i < 26 ? annee - 1 : annee;
    const debut = Date.UTC(year, 0, 1);
    const fin = year === annee ? maintenant.getTime() : Date.UTC(annee, 0, 1) - JOUR;
    const inscription = heure(new Date(Date.parse(cle(new Date(debut + alea() * (fin - debut) * 0.85)))));
    const proprietaire = personne();
    const payer = (date: Date, type: string, montant: number, mois: string | null) => {
      const agent = type === 'ADHESION' ? regisseur : choix(agents);
      paiements.push({
        id: randomUUID(), motoId: id, type, montant, statut: 'PAYE', datePaiement: date, mois, numeroRecu: '', agent: `${agent.prenom} ${agent.nom}`, agentId: agent.id,
        year: date.getUTCFullYear(), modePaiement: mode(), createdAt: date, updatedAt: date,
      });
      encaisser(agent, date, montant);
      return date;
    };
    const premiere = echeanceApres(inscription, 1);
    const voulue = echeanceApres(prochaine, i % 9 === 4 ? -entre(1, 3) : 0);
    const echeance = voulue < premiere ? premiere : voulue;
    let dernier = payer(inscription, 'ADHESION', 5000, null);
    for (let e = premiere; e < echeance; e = echeanceApres(e, 1)) {
      const couvert = new Date(Date.UTC(e.getUTCFullYear(), e.getUTCMonth() - 1, 1));
      const jour = Math.min(Date.UTC(e.getUTCFullYear(), e.getUTCMonth(), entre(1, 10)), Date.parse(aujourdhui));
      dernier = payer(heure(new Date(jour)), 'COTISATION', 2000, `${MOIS[couvert.getUTCMonth()].toLowerCase()} ${couvert.getUTCFullYear()}`);
    }
    if (i % 23 === 7) payer(heure(new Date(Date.parse(cle(dernier)))), 'AMENDE_POLICE', 25000, null);
    motos.push({
      id, matricule: `ZG-${String(1000 + i * 37)}-${choix(['A', 'B', 'C'])}`, marque: choix(['TVS', 'Bajaj', 'Yamaha', 'Haojue']), modele: choix(['Star 125', 'Boxer 100', 'Crypton', 'Jakarta 125']),
      annee: entre(2018, year), couleur: choix(['Noir', 'Rouge', 'Bleu']), proprietaireId: proprietaire, conducteurId: chance(0.6) ? proprietaire : personne(), permis: `PRM-${String(i + 1).padStart(4, '0')}`,
      statut: 'ACTIVE', enRetard: echeance < maintenant, montantPenalite: 10000, prochainPaiement: echeance, dernierPaiement: dernier, year, createdAt: inscription,
    });
  }

  // ─── Urbanisme : mêmes types et montants que l'application ─────────────────
  const DOSSIERS: [string, string, number][] = [
    ['autorisation-travaux', 'Autorisation de travaux', 2500], ['certificat-conformite', 'Certificat de conformité', 2000], ['titre-foncier', 'Titre foncier', 10000], ['permis-construire', 'Permis de construire', 0],
  ];
  const dossiers = Array.from({ length: 96 }, (_, i) => {
    const jour = i < 4 ? Date.parse(aujourdhui) - i * JOUR : ouverture + alea() * (Date.parse(aujourdhui) - ouverture);
    const date = heure(new Date(Date.parse(cle(new Date(jour)))));
    const [type, libelle, prix] = DOSSIERS[i % 12 === 11 ? 3 : i % 3];
    const surface = type === 'permis-construire' ? entre(9, 24) * 10 : null;
    const montant = surface ? surface * 5000 : prix;
    const statut = (maintenant.getTime() - date.getTime()) / JOUR < 20 && i % 4 !== 1 ? 'EN_ATTENTE' : chance(0.1) ? 'REJETE' : 'VALIDE';
    const valide = statut === 'VALIDE';
    const agent = choix(agents);
    if (valide) encaisser(agent, date, montant);
    return {
      id: randomUUID(), numero: '', contribuableId: personne(), agentId: agent.id, type, description: `${libelle} - ${choix(QUARTIERS)}`, surface, localisation: choix(QUARTIERS), nature: choix(['Habitation', 'Commercial']),
      montant, statut, year: date.getUTCFullYear(), modePaiement: mode(), encaisseLe: valide ? date : null, encaissePar: valide ? agent.id : null, createdAt: date, updatedAt: date,
    };
  });

  // ─── Numéros officiels, dans l'ordre des dates ─────────────────────────────
  const numeroter = <T extends { createdAt: Date }>(lignes: T[], prefixe: string, largeur: number, poser: (ligne: T, numero: string) => void) => {
    const rangs = new Map<number, number>();
    for (const l of [...lignes].sort((a, b) => a.createdAt.getTime() - b.createdAt.getTime())) {
      const y = l.createdAt.getUTCFullYear();
      const n = (rangs.get(y) ?? 0) + 1;
      rangs.set(y, n);
      poser(l, `${prefixe}-${y}-${String(n).padStart(largeur, '0')}`);
    }
  };
  numeroter(tickets, 'TX', 3, (l, n) => (l.numero = n));
  numeroter(actes, 'EC', 5, (l, n) => (l.numero = n));
  numeroter(dossiers, 'URB', 5, (l, n) => (l.numero = n));
  numeroter(commissions, 'CF', 5, (l, n) => (l.numero = n));
  numeroter(expeditions, 'EXP', 5, (l, n) => (l.numero = n));
  numeroter(loyers.filter((l) => l.statut === 'PAYE'), 'MAR', 5, (l, n) => (l.numeroRecu = n));
  numeroter(paiements, 'MOTO', 5, (l, n) => (l.numeroRecu = n));

  await parLots(tickets, (data) => prisma.transaction.createMany({ data }));
  await parLots(actes, (data) => prisma.etatCivilRequest.createMany({ data }));
  await prisma.urbanismeCase.createMany({ data: dossiers });
  await prisma.marketPlace.createMany({ data: places });
  await parLots(loyers, (data) => prisma.marketPayment.createMany({ data }));
  await prisma.motoRegistration.createMany({ data: motos });
  await parLots(paiements, (data) => prisma.motoPayment.createMany({ data }));
  await prisma.fisherman.createMany({ data: pecheurs });
  await prisma.fishingBoat.createMany({ data: pirogues });
  await parLots(commissions, (data) => prisma.fishCommission.createMany({ data }));
  await prisma.refrigeratedTruck.createMany({ data: camions });
  await prisma.shippingExpedition.createMany({ data: expeditions });

  // ─── Clôtures : validées, sauf hier et avant-hier ; caisse du jour ouverte ─
  const recents = new Set([1, 2].map((n) => cle(new Date(maintenant.getTime() - n * JOUR))));
  const clotures = [...caisse.values()].filter((c) => c.jour < aujourdhui).map((c) => {
    const ecart = chance(0.05) ? -choix([100, 200, 500, 1000]) : 0;
    const valide = !recents.has(c.jour);
    const soir = new Date(Date.parse(c.jour) + 18 * 3_600_000);
    return {
      id: randomUUID(), jour: new Date(c.jour), agentId: c.agent.id, montantAttendu: c.montant, montantCompte: c.montant + ecart, ecart, nombre: c.nombre,
      observations: ecart ? 'Erreur de rendu de monnaie' : null, statut: valide ? 'VALIDEE' : 'CLOTUREE', cloturePar: `${c.agent.prenom} ${c.agent.nom}`,
      validePar: valide ? `${regisseur.prenom} ${regisseur.nom}` : null, valideLe: valide ? new Date(soir.getTime() + 14 * 3_600_000) : null, createdAt: soir, updatedAt: soir,
    };
  });
  await parLots(clotures, (data) => prisma.cashClosure.createMany({ data }));

  // ─── Budget ────────────────────────────────────────────────────────────────
  const avancement = (maintenant.getTime() - Date.UTC(annee, 0, 1)) / (366 * JOUR);
  const LIGNES: [string, string, string, number, number][] = [
    ['FONC', 'Fonctionnement général', 'Charges courantes de la mairie', 12_000_000, 0.96], ['PERS', 'Personnel', 'Salaires et indemnités', 18_000_000, 1],
    ['VOIR', 'Voirie et assainissement', 'Entretien des pistes et drainage', 9_500_000, 0.72], ['EDUC', 'Éducation', 'Écoles et fournitures', 6_000_000, 0.85],
    ['SANT', 'Santé', 'Poste de santé et médicaments', 5_500_000, 0.8], ['EQUI', 'Équipements municipaux', 'Matériel et maintenance', 7_000_000, 0.55], ['JEUN', 'Jeunesse et sports', 'Formations et tournois', 2_500_000, 0.6],
  ];
  await prisma.budgetLine.createMany({
    data: [annee - 1, annee].flatMap((year) => LIGNES.map(([code, libelle, description, prevu, taux]) => ({
      id: randomUUID(), code, libelle, description, prevu: year === annee ? prevu : prevu * 0.9, depense: Math.round((prevu * taux * (year === annee ? avancement : 0.88)) / 1000) * 1000, year,
    }))),
  });
  const DEMANDES: [string, string, number, string, string | null][] = [
    ['Service technique', 'Réparation de la piste d’Abéné', 1_850_000, 'EN_ATTENTE', null], ['Poste de santé', 'Réfrigérateur pour vaccins', 620_000, 'EN_ATTENTE', null],
    ['École de Diannah', 'Tables-bancs (40 unités)', 980_000, 'EN_ATTENTE', null], ['Marché central', 'Réparation des toilettes publiques', 450_000, 'EN_ATTENTE', null],
    ['Cabinet du maire', 'Fournitures de bureau', 185_000, 'APPROUVE', null], ['Service technique', 'Groupe électrogène', 1_200_000, 'APPROUVE', null],
    ['État civil', 'Registres et armoire sécurisée', 340_000, 'APPROUVE', null], ['Jeunesse et sports', 'Tournoi inter-quartiers', 300_000, 'APPROUVE', null],
    ['Cabinet du maire', 'Achat d’un véhicule', 9_500_000, 'REJETE', 'Dépense non prévue au budget voté'],
  ];
  const ilYA = (jours: number) => new Date(Math.max(Date.UTC(annee, 0, 1), maintenant.getTime() - jours * JOUR));
  await prisma.budgetRequest.createMany({
    data: DEMANDES.map(([service, description, montant, statut, motif], i) => ({
      id: randomUUID(), service, description, montant, statut, motif, year: annee, requestedById: finances.id, approvedById: statut === 'EN_ATTENTE' ? null : superAdmin.id,
      createdAt: ilYA(statut === 'EN_ATTENTE' ? i + 1 : 25 + i * 18),
    })),
  });

  // ─── Suivi : journal d'audit, incidents, notifications ─────────────────────
  const GESTES: [string, string, string, string][] = [
    ['Connexion', 'Authentification', 'Connexion réussie', 'success'], ['Création transaction', 'Transactions', 'Ticket enregistré', 'success'], ['Clôture de caisse', 'Caisse', 'Caisse du jour clôturée', 'success'],
    ['Annulation transaction', 'Transactions', 'Ticket annulé : erreur de saisie', 'warning'], ['Échec de connexion', 'Authentification', 'Mot de passe incorrect', 'error'], ['Export', 'Rapports', 'Export du journal des recettes', 'success'],
  ];
  const equipe = [...agents, ...quais, civil, regisseur, finances, superAdmin];
  await prisma.auditLog.createMany({
    data: Array.from({ length: 260 }, (_, i) => {
      const u = choix(equipe);
      const [action, module, details, status] = choix(GESTES);
      return { id: randomUUID(), userId: u.id, userName: `${u.prenom} ${u.nom}`, role: u.role, action, module, details, status, ipAddress: `10.0.0.${entre(2, 60)}`, year: annee, timestamp: ilYA((i * 3 + alea()) / 24) };
    }),
  });
  const incident = (i: number, source: string, lieu: string, message: string, statut: string, occurrences: number) => ({
    id: randomUUID(), signature: `demo-${i}`, source, lieu, message, statut, occurrences, role: 'AGENT', userName: 'Fatou Sarr', premiereFois: ilYA(i + 3), derniereFois: ilYA(i + 0.04),
  });
  await prisma.incident.createMany({
    data: [
      incident(0, 'navigateur', '/recettes', 'Connexion au serveur perdue pendant l’enregistrement', 'nouveau', 4),
      incident(1, 'serveur', 'GET /api/v1/exports/report-data', 'Délai dépassé pendant la préparation du rapport', 'nouveau', 2),
      incident(6, 'navigateur', '/motos', 'Photo trop lourde refusée', 'nouveau', 7),
    ],
  });
  const enRetard = motos.filter((m) => m.enRetard).length;
  const notif = (u: Compte, type: string, titre: string, message: string, heures: number, lu = false) => ({
    id: randomUUID(), userId: u.id, type, titre, message, lu, readAt: lu ? maintenant : null, year: annee, createdAt: ilYA(heures / 24),
  });
  await prisma.appNotification.createMany({
    data: [
      ...[admin, superAdmin, regisseur].flatMap((u) => [
        notif(u, 'alerte', 'Motos en retard', `${enRetard} motos n’ont pas payé leur cotisation.`, 2),
        notif(u, 'info', 'Clôtures à valider', 'Des caisses d’hier attendent la validation du régisseur.', 9),
        notif(u, 'succes', 'Rapport mensuel prêt', 'Les recettes du mois dernier sont consolidées.', 60, true),
      ]),
      notif(finances, 'info', 'Demandes en attente', '4 demandes budgétaires attendent une décision.', 5),
      notif(agents[0], 'info', 'Caisse à clôturer', 'Pensez à clôturer votre caisse ce soir.', 3),
      notif(civil, 'info', 'Demandes à traiter', 'Des demandes d’actes attendent votre traitement.', 4),
      notif(quais[0], 'info', 'Commissions à valider', 'Des pesées du jour attendent leur validation.', 4),
    ],
  });

  // ─── Formations (module masqué dans le menu) ───────────────────────────────
  const FORMATIONS: [string, string, string, number][] = [['Transformation halieutique', 'Pêche', 'TERMINEE', 1], ['Initiation au numérique', 'Informatique', 'TERMINEE', 5], ['Réparation de moteurs', 'Mécanique', 'EN_COURS', 9]];
  await prisma.trainingProgram.createMany({
    data: FORMATIONS.map(([nom, domaine, statut, mois]) => ({
      id: randomUUID(), nom, domaine, duree: '3 mois', responsable: 'Mme Sané', budget: 1_500_000, dateDebut: new Date(Date.UTC(annee, mois, 1)), dateFin: new Date(Date.UTC(annee, mois + 3, 0)), statut, year: annee,
    })),
  });

  const total = [...caisse.values()].filter((c) => c.jour.startsWith(String(annee))).reduce((s, c) => s + c.montant, 0);
  console.log(`${contribuables.length} contribuables, ${tickets.length} tickets, ${actes.length} actes, ${motos.length} motos (${enRetard} en retard), ${loyers.length} loyers, ${clotures.length} clôtures.`);
  console.log(`Recettes ${annee} : ${total.toLocaleString('fr-FR')} FCFA.`);
}

main()
  .catch((erreur) => {
    console.error(erreur);
    process.exitCode = 1;
  })
  .finally(() => prisma.$disconnect());
