-- Données FICTIVES de démonstration pour TOUS les tableaux de bord (vidéo, soutenance) : de début d'année à aujourd'hui.
-- Tout porte d'abord un identifiant « fictif-… », converti à la fin en UUID au préfixe fixe (jamais affiché) : donnees-fictives-retirer.sql les retire toutes, et
-- uniquement elles. Les numéros affichés (TK-, DA-, DU-, CM-, EX-, TQ-, RL-, RM-) n'emploient aucun préfixe des
-- séries réelles (TX-, EC-, URB-, CF-, EXP-, MAR-, MOTO-) : les compteurs des vrais numéros n'en tiennent pas compte.
-- Lancé dans la transaction ouverte par scripts/donnees-fictives.sh, juste après donnees-fictives-retirer.sql.

-- Outils de la session (schéma temporaire, disparaissent à la déconnexion).
-- Hasard reproductible : un entier positif tiré d'un texte.
CREATE OR REPLACE FUNCTION pg_temp.fictif_h(graine text) RETURNS bigint LANGUAGE sql IMMUTABLE AS
  $$ SELECT abs(hashtext(graine))::bigint $$;
-- Heure de guichet (8 h à 17 h) ; aujourd'hui, jamais dans le futur.
CREATE OR REPLACE FUNCTION pg_temp.fictif_heure(jour date, h bigint) RETURNS timestamp LANGUAGE sql STABLE AS $$
  SELECT CASE WHEN jour >= current_date
              THEN GREATEST(current_date::timestamp, localtimestamp - (h % 240) * interval '1 minute')
              ELSE jour + time '08:00' + (h % 540) * interval '1 minute' END $$;

-- Jours couverts : de début d'année (au moins 30 jours en arrière) à aujourd'hui.
CREATE TEMP TABLE fictif_jours ON COMMIT DROP AS
SELECT d::date AS jour, (current_date - d::date) AS age, extract(isodow FROM d)::int AS dow
FROM generate_series(LEAST(date_trunc('year', current_date)::date, current_date - 30), current_date, interval '1 day') AS d;

-- ─── Équipe ─────────────────────────────────────────────────────────────────────────────────────
-- Mot de passe « ! » : pas une empreinte bcrypt, connexion impossible. Domaine « .invalid » (RFC 2606) : aucun courriel.
INSERT INTO "User" ("id", "email", "password", "nom", "prenom", "role", "telephone", "isActive", "lastLogin", "createdAt", "updatedAt")
SELECT a.id, a.courriel || '@kafountine.invalid', '!', a.nom, a.prenom, a.role, NULL, true, now() - interval '3 hours',
       date_trunc('year', now()), now()
FROM (VALUES ('fictif-agent-1', 'm.diedhiou', 'Mariama', 'Diédhiou', 'AGENT'), ('fictif-agent-2', 'o.sane', 'Ousseynou', 'Sané', 'AGENT'),
             ('fictif-agent-3', 'a.badji', 'Aïssatou', 'Badji', 'AGENT'), ('fictif-agent-4', 'b.coly', 'Babacar', 'Coly', 'AGENT'),
             ('fictif-quai-1', 'i.dieme', 'Ibou', 'Diémé', 'QUAI_PECHE'), ('fictif-civil-1', 'n.bodian', 'Ndèye', 'Bodian', 'ETAT_CIVIL'))
     AS a(id, courriel, prenom, nom, role);

-- ─── Contribuables ──────────────────────────────────────────────────────────────────────────────
-- Indicatif « 00 », qui n'existe pas au Sénégal : aucun vrai numéro ne peut coïncider.
INSERT INTO "Contribuable" ("id", "nin", "nom", "prenom", "dateNaiss", "lieuNaiss", "adresse", "telephone", "profession", "zone",
                            "typeContribuable", "montantImpot", "isActive", "createdAt", "updatedAt")
SELECT 'fictif-contrib-' || i, NULL,
       (ARRAY['Diatta', 'Manga', 'Tendeng', 'Goudiaby', 'Sagna', 'Bassène', 'Diémé', 'Mendy', 'Sambou', 'Bodian', 'Sonko', 'Mané',
              'Coly', 'Badji', 'Sané', 'Diédhiou', 'Camara', 'Faye', 'Cissé', 'Ndiaye'])[1 + (i * 7) % 20],
       (ARRAY['Fatoumata', 'Ibrahima', 'Khady', 'Moussa', 'Ndeye', 'Cheikh', 'Awa', 'Pape', 'Lamine', 'Binta', 'Ousmane', 'Rokhaya',
              'Malang', 'Sira', 'Abdoulaye', 'Coumba', 'Seydou', 'Marie', 'Bakary', 'Aminata', 'Youssouf', 'Mariama', 'Alioune', 'Fatou'])[1 + (i * 5) % 24],
       DATE '1965-01-01' + (i * 397) % 13000, (ARRAY['Kafountine', 'Ziguinchor', 'Bignona', 'Abéné', 'Dakar'])[1 + i % 5], q.quartier,
       '+221 00 000 00 ' || lpad(i::text, 2, '0'),
       (ARRAY['Commerçante', 'Pêcheur', 'Conducteur de moto', 'Couturier', 'Restauratrice', 'Maçon', 'Menuisier', 'Mareyeuse',
              'Enseignant', 'Agriculteur', 'Hôtelier', 'Mécanicien'])[1 + i % 12],
       q.quartier, CASE WHEN i % 8 = 0 THEN 'ENTREPRISE' ELSE 'PARTICULIER' END, (2 + i % 39) * 1000, true,
       now() - (i * 6) * interval '1 day', now() - (i * 6) * interval '1 day'
FROM generate_series(1, 40) AS i
CROSS JOIN LATERAL (SELECT (ARRAY['Kafountine Escale', 'Quartier Pêcheur', 'Diannah', 'Abéné', 'Albadar', 'Kassoumaye', 'Kabadio', 'Niafrang'])[1 + (i * 3) % 8] AS quartier) q;

-- ─── Tickets : agents de terrain (3 à 6 par jour) et agent du quai (2 à 3 par jour) ──────────────
-- Les tarifs viennent du catalogue en base. Environ 1,5 % de tickets annulés.
WITH services AS (
  SELECT row_number() OVER (ORDER BY s.ordre) - 1 AS k, count(*) OVER () AS n, s.groupe, t."categoryId" AS categorie, t."nom", t."tarif"
  FROM (VALUES (1, 'terrain', 'Etals - Petit etalage'), (2, 'terrain', 'Etals - Petit etalage'), (3, 'terrain', 'Etals - Grand etalage'),
               (4, 'terrain', 'Etals - Marchand ambulant'), (5, 'terrain', 'Commerces sedentaires - Boutique'),
               (6, 'terrain', 'Commerces sedentaires - Petite cantine'), (7, 'terrain', 'Ateliers artisanaux - Restaurant'),
               (8, 'terrain', 'Ateliers artisanaux - Couture'), (9, 'terrain', 'Abattoirs - Petit ruminant'),
               (10, 'terrain', 'Taxe ordures menageres - Hotel'), (11, 'terrain', 'Taxe ordures menageres - Boutique simple'),
               (12, 'terrain', 'Transport sable - Camion 8 m3'), (13, 'terrain', 'Transport gravillon - Camion 16 m3'),
               (14, 'terrain', 'Affectations - Autorisation d''occuper'),
               (21, 'quai', 'Etals - Poissonnerie (etalage)'), (22, 'quai', 'Transport poisson - Moto chargeant poisson')) AS s(ordre, groupe, nom)
  JOIN "MunicipalTariffItem" t ON t."nom" = s.nom AND t."isActive"
),
par_groupe AS (
  SELECT groupe, row_number() OVER (PARTITION BY groupe ORDER BY k) - 1 AS k, count(*) OVER (PARTITION BY groupe) AS n, categorie, "nom", "tarif"
  FROM services
),
lignes AS (
  SELECT j.jour, j.age, a.agent, a.groupe, r.i AS rang, pg_temp.fictif_h(j.jour || '-' || a.agent || '-' || r.i) AS h
  FROM fictif_jours j
  CROSS JOIN (VALUES ('fictif-agent-1', 'terrain', 6), ('fictif-agent-2', 'terrain', 5), ('fictif-agent-3', 'terrain', 5),
                     ('fictif-agent-4', 'terrain', 4), ('fictif-quai-1', 'quai', 3)) AS a(agent, groupe, maxi)
  CROSS JOIN generate_series(1, 6) AS r(i)
  WHERE r.i <= CASE WHEN j.dow = 7 THEN 1 ELSE a.maxi - 2 + pg_temp.fictif_h(j.jour || a.agent) % 3 END
),
tickets AS (
  SELECT l.*, s.categorie, s."nom" AS service, s."tarif",
         CASE WHEN s."tarif" >= 1000 THEN 1 + l.h % 3 ELSE 5 + l.h % 20 END AS quantite,
         row_number() OVER (ORDER BY l.jour, l.agent, l.rang) AS num, pg_temp.fictif_heure(l.jour, l.h) AS d
  FROM lignes l
  JOIN par_groupe s ON s.groupe = l.groupe AND s.k = l.h % s.n
)
INSERT INTO "Transaction" ("id", "numero", "contribuableId", "agentId", "categorie", "service", "quantite", "tarifUnitaire",
                           "montant", "modePaiement", "statut", "date", "year", "createdAt", "updatedAt")
SELECT 'fictif-tx-' || num, 'TK-' || extract(year FROM jour)::int || '-' || lpad(num::text, 5, '0'),
       'fictif-contrib-' || (1 + (h / 7) % 40), agent, categorie, service, quantite, "tarif", "tarif" * quantite,
       CASE WHEN h % 4 = 0 THEN 'MOBILE_MONEY' ELSE 'ESPECE' END,
       CASE WHEN h % 67 = 0 AND age > 0 THEN 'ANNULE' ELSE 'PAYE' END,
       d, extract(year FROM jour)::int, d, d  -- la caisse date les tickets par « createdAt » : même heure que le ticket
FROM tickets;

-- ─── Tickets des vrais comptes agent : leur tableau de bord ne montre que les tickets du compte connecté ───
-- Identifiants « fictif-txagent-… » (retirés avec le reste), numéros « TA-… » hors des séries réelles ; 30 derniers jours.
WITH services AS (
  SELECT row_number() OVER (ORDER BY t."nom") - 1 AS k, count(*) OVER () AS n, t."categoryId" AS categorie, t."nom", t."tarif"
  FROM "MunicipalTariffItem" t
  WHERE t."isActive" AND t."nom" IN ('Etals - Petit etalage', 'Etals - Grand etalage', 'Etals - Marchand ambulant', 'Commerces sedentaires - Boutique',
                                     'Ateliers artisanaux - Couture', 'Abattoirs - Petit ruminant', 'Taxe ordures menageres - Boutique simple',
                                     'Transport sable - Camion 8 m3')
),
agents AS (SELECT "id" AS agent FROM "User" WHERE "role" = 'AGENT' AND "isActive" AND "id" NOT LIKE 'fictif-%'),
lignes AS (
  SELECT j.jour, j.age, a.agent, r.i AS rang, pg_temp.fictif_h('ta-' || j.jour || '-' || a.agent || '-' || r.i) AS h
  FROM fictif_jours j CROSS JOIN agents a CROSS JOIN generate_series(1, 7) AS r(i)
  WHERE j.age <= 30 AND r.i <= CASE WHEN j.dow = 7 THEN 1 WHEN j.age = 0 THEN 5 ELSE 3 + pg_temp.fictif_h('ta-' || j.jour || a.agent) % 5 END
),
tickets AS (
  SELECT l.*, s.categorie, s."nom" AS service, s."tarif", CASE WHEN s."tarif" >= 1000 THEN 1 + l.h % 3 ELSE 5 + l.h % 20 END AS quantite,
         row_number() OVER (ORDER BY l.jour, l.agent, l.rang) AS num, pg_temp.fictif_heure(l.jour, l.h) AS d
  FROM lignes l JOIN services s ON s.k = l.h % s.n
)
INSERT INTO "Transaction" ("id", "numero", "contribuableId", "agentId", "categorie", "service", "quantite", "tarifUnitaire",
                           "montant", "modePaiement", "statut", "date", "year", "createdAt", "updatedAt")
SELECT 'fictif-txagent-' || num, 'TA-' || extract(year FROM jour)::int || '-' || lpad(num::text, 5, '0'), 'fictif-contrib-' || (1 + (h / 7) % 40),
       agent, categorie, service, quantite, "tarif", "tarif" * quantite, CASE WHEN h % 4 = 0 THEN 'MOBILE_MONEY' ELSE 'ESPECE' END,
       CASE WHEN h % 67 = 0 AND age > 0 THEN 'ANNULE' ELSE 'PAYE' END, d, extract(year FROM jour)::int, d, d
FROM tickets;

-- ─── État civil : demandes des jours ouvrés (et d'aujourd'hui) ───────────────────────────────────
-- Récentes : près de la moitié en attente ; 4 % rejetées ; les autres délivrées (et encaissées).
WITH actes AS (
  SELECT * FROM (VALUES (0, 'Extrait de naissance', 300), (1, 'Extrait de naissance', 300), (2, 'Extrait de naissance', 300),
                        (3, 'Bulletin de naissance', 500), (4, 'Copie littérale de naissance', 500), (5, 'Certificat de résidence', 500),
                        (6, 'Certificat de résidence', 500), (7, 'Extrait de mariage', 500), (8, 'Certificat de célibat', 500),
                        (9, 'Extrait de décès', 500), (10, 'Célébration de mariage (couple sénégalais)', 5000)) AS a(k, nom, prix)
),
lignes AS (
  SELECT j.jour, j.age, r.i, pg_temp.fictif_h('ec-' || j.jour || '-' || r.i) AS h
  FROM fictif_jours j CROSS JOIN generate_series(1, 6) AS r(i)
  WHERE (j.dow < 6 OR j.age = 0) AND r.i <= 3 + pg_temp.fictif_h('ec-' || j.jour) % 4
),
demandes AS (
  SELECT l.*, a.nom, a.prix, CASE WHEN a.prix >= 5000 THEN 1 ELSE 1 + l.h % 3 END AS exemplaires,
         CASE WHEN l.age < 4 AND l.h % 100 < 45 THEN 'EN_ATTENTE' WHEN l.h % 25 = 0 THEN 'REJETEE' ELSE 'DELIVREE' END AS statut,
         row_number() OVER (ORDER BY l.jour, l.i) AS num, pg_temp.fictif_heure(l.jour, l.h) AS d
  FROM lignes l JOIN actes a ON a.k = l.h % 11
)
INSERT INTO "EtatCivilRequest" ("id", "numero", "contribuableId", "agentId", "typeDocument", "exemplaires", "montant", "statut",
                                "observations", "year", "createdAt", "updatedAt", "modePaiement", "encaisseLe", "encaissePar")
SELECT 'fictif-ec-' || num, 'DA-' || extract(year FROM jour)::int || '-' || lpad(num::text, 5, '0'), 'fictif-contrib-' || (1 + (h / 3) % 40),
       'fictif-civil-1', nom, exemplaires, prix * exemplaires, statut,
       CASE WHEN statut = 'REJETEE' THEN 'Registre introuvable pour cette année' END, extract(year FROM jour)::int, d, d,
       CASE WHEN h % 4 = 0 THEN 'MOBILE_MONEY' ELSE 'ESPECE' END,
       CASE WHEN statut = 'DELIVREE' THEN d END, CASE WHEN statut = 'DELIVREE' THEN 'fictif-civil-1' END
FROM demandes;

-- ─── Urbanisme : 48 dossiers sur l'année, les plus récents en attente de validation ──────────────
WITH dossiers AS (
  SELECT i, pg_temp.fictif_h('urb-' || i) AS h,
         CASE WHEN i <= 5 THEN current_date - (i - 1)
              ELSE LEAST(date_trunc('year', current_date)::date, current_date - 30)
                   + (pg_temp.fictif_h('urb-j-' || i) % GREATEST(1, current_date - LEAST(date_trunc('year', current_date)::date, current_date - 30)))::int END AS jour
  FROM generate_series(1, 48) AS i
),
types AS (
  SELECT * FROM (VALUES (0, 'autorisation-travaux', 'Autorisation de travaux', 2500), (1, 'certificat-conformite', 'Certificat de conformité', 2000),
                        (2, 'titre-foncier', 'Titre foncier', 10000), (3, 'permis-construire', 'Permis de construire', 25000)) AS t(k, code, libelle, prix)
),
complets AS (
  SELECT d.*, t.code, t.libelle, t.prix, pg_temp.fictif_heure(d.jour, d.h) AS quand,
         'fictif-agent-' || (1 + d.h % 4) AS agent,
         CASE WHEN current_date - d.jour < 20 AND d.i % 4 <> 1 THEN 'EN_ATTENTE' WHEN d.h % 10 = 0 THEN 'REJETE' ELSE 'VALIDE' END AS statut,
         (ARRAY['Kafountine Escale', 'Diannah', 'Abéné', 'Albadar', 'Kassoumaye', 'Kabadio'])[1 + d.h % 6] AS lieu,
         row_number() OVER (ORDER BY d.jour, d.i) AS num
  FROM dossiers d JOIN types t ON t.k = CASE WHEN d.i % 6 = 5 THEN 3 ELSE d.h % 3 END
)
INSERT INTO "UrbanismeCase" ("id", "numero", "contribuableId", "agentId", "type", "description", "surface", "localisation", "nature",
                             "montant", "statut", "year", "createdAt", "updatedAt", "modePaiement", "encaisseLe", "encaissePar")
SELECT 'fictif-urb-' || i, 'DU-' || extract(year FROM jour)::int || '-' || lpad(num::text, 5, '0'), 'fictif-contrib-' || (1 + (h / 5) % 40),
       agent, code, libelle || ' - ' || lieu, CASE WHEN code = 'permis-construire' THEN (9 + h % 16) * 10 END, lieu,
       CASE WHEN h % 3 = 0 THEN 'Commercial' ELSE 'Habitation' END, prix, statut, extract(year FROM jour)::int, quand, quand,
       CASE WHEN h % 4 = 0 THEN 'MOBILE_MONEY' ELSE 'ESPECE' END,
       CASE WHEN statut = 'VALIDE' THEN quand END, CASE WHEN statut = 'VALIDE' THEN agent END
FROM complets;

-- ─── Quai de pêche : pêcheurs, pirogues, commissions, camions et expéditions ─────────────────────
INSERT INTO "Fisherman" ("id", "nom", "prenom", "telephone", "nin", "adresse", "statut", "year", "createdAt", "updatedAt")
SELECT 'fictif-pecheur-' || i,
       (ARRAY['Diatta', 'Sambou', 'Bodian', 'Sonko', 'Mané', 'Badji', 'Coly', 'Manga', 'Tendeng', 'Goudiaby'])[1 + (i * 3) % 10],
       (ARRAY['Lamine', 'Ousmane', 'Malang', 'Bakary', 'Seydou', 'Youssouf', 'Alioune', 'Moussa', 'Ibrahima', 'Abdoulaye', 'Pape', 'Mamadou'])[1 + (i * 7) % 12],
       NULL, NULL, (ARRAY['Quartier Pêcheur', 'Kafountine Escale', 'Diannah', 'Abéné'])[1 + i % 4],
       CASE WHEN i % 13 = 0 THEN 'INACTIF' ELSE 'ACTIF' END, extract(year FROM current_date)::int,
       date_trunc('year', now()) + i * interval '2 days', date_trunc('year', now()) + i * interval '2 days'
FROM generate_series(1, 32) AS i;

INSERT INTO "FishingBoat" ("id", "nom", "immatriculation", "type", "taille", "moteur", "statut", "pecheurId", "year", "createdAt", "updatedAt")
SELECT 'fictif-pirogue-' || i,
       (ARRAY['Teranga', 'Yaye Khady', 'Touba Darou', 'Kaïra', 'Aline Sitoé', 'Le Courage', 'Bonne Mère', 'Casamance'])[1 + i % 8],
       'KF-' || extract(year FROM current_date)::int % 100 || '-9' || lpad(i::text, 2, '0'), 'Pirogue', 8 + (i * 5) % 15,
       (ARRAY['Yamaha 40', 'Yamaha 60', 'Suzuki 40'])[1 + i % 3], 'ACTIF', 'fictif-pecheur-' || i, extract(year FROM current_date)::int,
       date_trunc('year', now()) + i * interval '2 days', date_trunc('year', now()) + i * interval '2 days'
FROM generate_series(1, 24) AS i;

-- Pesées : 1 à 3 par jour ; celles des 3 derniers jours restent à valider.
WITH lignes AS (
  SELECT j.jour, j.age, r.i, pg_temp.fictif_h('cf-' || j.jour || '-' || r.i) AS h
  FROM fictif_jours j CROSS JOIN generate_series(1, 3) AS r(i)
  WHERE r.i <= 1 + pg_temp.fictif_h('cf-' || j.jour) % 3
),
pesees AS (SELECT l.*, row_number() OVER (ORDER BY l.jour, l.i) AS num, pg_temp.fictif_heure(l.jour, l.h) AS d FROM lignes l)
INSERT INTO "FishCommission" ("id", "numero", "poids", "typePoisson", "temperatura", "observations", "statut", "date", "pecheurId", "year", "createdAt", "updatedAt")
SELECT 'fictif-cf-' || num, 'CM-' || extract(year FROM jour)::int || '-' || lpad(num::text, 5, '0'), 60 + h % 840,
       (ARRAY['Thiof', 'Maquereau', 'Sardinelle', 'Capitaine', 'Sole', 'Barracuda'])[1 + h % 6], h % 5, NULL,
       CASE WHEN age < 3 THEN 'ENREGISTREE' ELSE 'VALIDEE' END, d, 'fictif-pecheur-' || (1 + (h / 7) % 32), extract(year FROM jour)::int, d, d
FROM pesees;

INSERT INTO "RefrigeratedTruck" ("id", "immatriculation", "marque", "modele", "capacite", "chauffeur", "telephone", "statut", "year", "createdAt", "updatedAt")
SELECT 'fictif-camion-' || i, 'DK-9' || lpad(i::text, 3, '0') || '-FR', (ARRAY['Isuzu', 'Mercedes', 'Renault'])[1 + i % 3], NULL,
       (ARRAY[1000, 5000, 8000, 15000, 22000, 8000])[i], (ARRAY['Lamine Sonko', 'Bakary Mané', 'Ousmane Diatta', 'Seydou Coly', 'Malang Badji', 'Pape Sambou'])[i],
       NULL, 'ACTIF', extract(year FROM current_date)::int, date_trunc('year', now()), date_trunc('year', now())
FROM generate_series(1, 6) AS i;

-- Expéditions : environ 4 jours sur 10 ; payées (taxe de passage encaissée) sauf celles du jour.
CREATE TEMP TABLE fictif_expeditions ON COMMIT DROP AS
WITH lignes AS (
  SELECT j.jour, j.age, pg_temp.fictif_h('exp-' || j.jour) AS h
  FROM fictif_jours j
  WHERE j.dow <> 7 AND (pg_temp.fictif_h('exp-' || j.jour) % 10 < 4 OR j.age = 0)
)
SELECT l.*, row_number() OVER (ORDER BY l.jour) AS num, pg_temp.fictif_heure(l.jour, l.h) AS d, 1 + l.h % 6 AS camion,
       (ARRAY[1000, 5000, 8000, 15000, 22000, 8000])[1 + l.h % 6] AS capacite
FROM lignes l;

INSERT INTO "Transaction" ("id", "numero", "contribuableId", "agentId", "categorie", "service", "quantite", "tarifUnitaire",
                           "montant", "modePaiement", "statut", "date", "year", "createdAt", "updatedAt")
SELECT 'fictif-txexp-' || e.num, 'TQ-' || extract(year FROM e.jour)::int || '-' || lpad(e.num::text, 5, '0'), 'fictif-contrib-' || (1 + e.h % 40),
       'fictif-quai-1', t."categoryId", t."nom", 1, t."tarif", t."tarif", 'ESPECE', 'PAYE', e.d, extract(year FROM e.jour)::int, e.d, e.d
FROM fictif_expeditions e
JOIN "MunicipalTariffItem" t ON t."nom" = 'Camions frigorifiques charge - '
     || CASE WHEN e.capacite <= 1000 THEN '0-1 tonne' WHEN e.capacite <= 10000 THEN '1-10 tonnes' WHEN e.capacite <= 20000 THEN '10-20 tonnes' ELSE '+20 tonnes' END
WHERE e.age > 0;

INSERT INTO "ShippingExpedition" ("id", "numero", "date", "poids", "destination", "montant", "statut", "observations", "camionId", "year",
                                  "createdAt", "updatedAt", "transactionId")
SELECT 'fictif-exp-' || e.num, 'EX-' || extract(year FROM e.jour)::int || '-' || lpad(e.num::text, 5, '0'), e.d,
       round(e.capacite * (0.6 + (e.h % 40) / 100.0)), (ARRAY['Dakar', 'Ziguinchor', 'Banjul', 'Kaolack'])[1 + e.h % 4], NULL,
       CASE WHEN e.age = 0 THEN 'PLANIFIEE' WHEN e.age < 2 THEN 'EN_COURS' ELSE 'LIVREE' END, NULL,
       'fictif-camion-' || e.camion, extract(year FROM e.jour)::int, e.d, e.d, x."id"
FROM fictif_expeditions e
LEFT JOIN "Transaction" x ON x."id" = 'fictif-txexp-' || e.num;

-- ─── Marché : 24 places (Blocs E et F) et loyers mensuels ────────────────────────────────────────
-- Une place sur 6 libre ; mois en cours impayé pour un tiers des occupants ; deux mauvais payeurs en retard.
INSERT INTO "MarketPlace" ("id", "numeroPlace", "type", "zone", "occupantId", "activite", "telephone", "dateAttribution", "tarif", "periode",
                           "statut", "year", "createdAt", "updatedAt")
SELECT 'fictif-place-' || i, p.bloc || '-' || lpad(p.rang::text, 2, '0'), t.type, 'Bloc ' || p.bloc,
       CASE WHEN p.occupee THEN 'fictif-contrib-' || i END, CASE WHEN p.occupee THEN t.activite END,
       CASE WHEN p.occupee THEN '+221 00 000 00 ' || lpad(i::text, 2, '0') END,
       CASE WHEN p.occupee THEN date_trunc('year', now()) - interval '3 months' + i * interval '4 days' END,
       COALESCE((SELECT "tarif" FROM "MunicipalTariffItem" WHERE "nom" = t.service AND "isActive" LIMIT 1), 5000), 'mois',
       CASE WHEN p.occupee THEN 'OCCUPEE' ELSE 'LIBRE' END, extract(year FROM current_date)::int, date_trunc('year', now()), date_trunc('year', now())
FROM generate_series(1, 24) AS i
CROSS JOIN LATERAL (SELECT CASE WHEN i <= 16 THEN 'E' ELSE 'F' END AS bloc, CASE WHEN i <= 16 THEN i ELSE i - 16 END AS rang, i % 6 <> 3 AS occupee) p
CROSS JOIN LATERAL (SELECT * FROM (VALUES (0, 'Boutique', 'Commerces sedentaires - Boutique', 'Alimentation'),
                                          (1, 'Cantine', 'Commerces sedentaires - Petite cantine', 'Téléphonie'),
                                          (2, 'Grande cantine', 'Commerces sedentaires - Grande cantine', 'Grossiste'),
                                          (3, 'Atelier', 'Ateliers artisanaux - Couture', 'Couture')) AS v(k, type, service, activite)
                    WHERE v.k = i % 4) t
ON CONFLICT ("numeroPlace", "year") DO NOTHING;

WITH mois AS (
  SELECT m::date AS debut, extract(month FROM m)::int AS rang, extract(year FROM m)::int AS annee
  FROM generate_series(date_trunc('year', current_date), date_trunc('month', current_date), interval '1 month') AS m
),
loyers AS (
  SELECT p."id" AS place, p."tarif", substr(p."id", 14)::int AS i, m.*, pg_temp.fictif_h(p."id" || m.debut) AS h,
         m.debut = date_trunc('month', current_date) AS courant
  FROM "MarketPlace" p CROSS JOIN mois m
  WHERE p."id" LIKE 'fictif-place-%' AND p."statut" = 'OCCUPEE'
),
statuts AS (
  SELECT l.*,
         CASE WHEN l.i IN (5, 11) AND l.debut >= date_trunc('month', current_date) - interval '2 months' THEN CASE WHEN l.courant THEN 'EN_ATTENTE' ELSE 'RETARD' END
              WHEN l.courant AND l.h % 3 = 0 THEN 'EN_ATTENTE' ELSE 'PAYE' END AS statut,
         LEAST(l.debut + (l.h % 20) * interval '1 day', current_date::timestamp)::date AS jour
  FROM loyers l
),
numerotes AS (
  SELECT s.*, row_number() OVER (PARTITION BY s.statut = 'PAYE' ORDER BY s.debut, s.place) AS num FROM statuts s
)
INSERT INTO "MarketPayment" ("id", "placeId", "montant", "reference", "periode", "statut", "datePaiement", "year", "createdAt", "updatedAt",
                             "agentId", "numeroRecu", "modePaiement")
SELECT 'fictif-loyer-' || place || '-' || rang, place, "tarif", NULL,
       (ARRAY['Janvier', 'Février', 'Mars', 'Avril', 'Mai', 'Juin', 'Juillet', 'Août', 'Septembre', 'Octobre', 'Novembre', 'Décembre'])[rang] || ' ' || annee,
       statut, CASE WHEN statut = 'PAYE' THEN pg_temp.fictif_heure(jour, h) END, annee,
       CASE WHEN statut = 'PAYE' THEN pg_temp.fictif_heure(jour, h) ELSE debut END, CASE WHEN statut = 'PAYE' THEN pg_temp.fictif_heure(jour, h) ELSE debut END,
       CASE WHEN statut = 'PAYE' THEN 'fictif-agent-' || (1 + h % 4) END,
       CASE WHEN statut = 'PAYE' THEN 'RL-' || annee || '-' || lpad(num::text, 5, '0') END,
       CASE WHEN h % 4 = 0 THEN 'MOBILE_MONEY' ELSE 'ESPECE' END
FROM numerotes;

-- ─── Motos : 40 motos, adhésion puis cotisation mensuelle due le 10 ; une sur deux en retard (1 à 4 mois) ───
CREATE TEMP TABLE fictif_motos ON COMMIT DROP AS
WITH base AS (
  SELECT i, pg_temp.fictif_h('moto-' || i) AS h,
         LEAST(LEAST(date_trunc('year', current_date)::date, current_date - 60) + (i * 7) % 200, current_date - 150) AS inscription,
         (date_trunc('month', current_date) + CASE WHEN extract(day FROM current_date) > 10 THEN interval '1 month' ELSE interval '0' END
          + interval '9 days')::date AS echeance_a_jour,
         CASE WHEN i % 2 = 1 THEN 1 + (i / 2) % 4 ELSE 0 END AS retard
  FROM generate_series(1, 40) AS i
)
SELECT b.*, GREATEST((b.echeance_a_jour - b.retard * interval '1 month')::date, (date_trunc('month', b.inscription) + interval '1 month 9 days')::date) AS prochain
FROM base b;

INSERT INTO "MotoRegistration" ("id", "matricule", "marque", "modele", "annee", "couleur", "proprietaireId", "conducteurId",
                                "permis", "statut", "photo", "enRetard", "montantPenalite", "prochainPaiement",
                                "dernierPaiement", "year", "createdAt", "updatedAt")
SELECT 'fictif-moto-' || i, 'ZG-9' || lpad(i::text, 3, '0') || '-D', (ARRAY['TVS', 'Bajaj', 'Yamaha', 'Haojue'])[1 + h % 4],
       (ARRAY['Star 125', 'Boxer 100', 'Crypton', 'Jakarta 125'])[1 + h % 4], 2018 + h % 8, (ARRAY['Noir', 'Rouge', 'Bleu'])[1 + h % 3],
       'fictif-contrib-' || (1 + i % 40), 'fictif-contrib-' || (1 + (i + 13) % 40), NULL, 'ACTIVE', NULL, prochain < current_date, 10000,
       prochain + time '23:59:59', NULL, extract(year FROM inscription)::int, inscription + time '10:00', inscription + time '10:00'
FROM fictif_motos;

-- Adhésion le jour de l'inscription ; puis chaque mois couvert payé entre le 1er et le 10 du mois suivant.
WITH paiements AS (
  SELECT m.i, 'ADHESION' AS type, 5000 AS montant, NULL::date AS couvert, m.inscription AS jour, m.h FROM fictif_motos m
  UNION ALL
  SELECT m.i, 'COTISATION', 2000, c::date, LEAST((c + interval '1 month' + (pg_temp.fictif_h('cot-' || m.i || c) % 10) * interval '1 day')::date, current_date), m.h
  FROM fictif_motos m
  CROSS JOIN LATERAL generate_series(date_trunc('month', m.inscription), date_trunc('month', m.prochain) - interval '2 months', interval '1 month') AS c
),
numerotes AS (SELECT p.*, row_number() OVER (ORDER BY p.jour, p.i, p.type) AS num FROM paiements p)
INSERT INTO "MotoPayment" ("id", "motoId", "montant", "reference", "statut", "datePaiement", "mois", "numeroRecu", "agent",
                           "year", "createdAt", "updatedAt", "type", "agentId", "modePaiement")
SELECT 'fictif-motopay-' || n.num, 'fictif-moto-' || n.i, n.montant, NULL, 'PAYE', pg_temp.fictif_heure(n.jour, n.h + n.num),
       CASE WHEN n.couvert IS NOT NULL THEN (ARRAY['janvier', 'février', 'mars', 'avril', 'mai', 'juin', 'juillet', 'août', 'septembre', 'octobre',
            'novembre', 'décembre'])[extract(month FROM n.couvert)::int] || ' ' || extract(year FROM n.couvert)::int END,
       'RM-' || extract(year FROM n.jour)::int || '-' || lpad(n.num::text, 5, '0'), u."prenom" || ' ' || u."nom",
       extract(year FROM n.jour)::int, pg_temp.fictif_heure(n.jour, n.h + n.num), pg_temp.fictif_heure(n.jour, n.h + n.num),
       n.type, u."id", CASE WHEN (n.h + n.num) % 4 = 0 THEN 'MOBILE_MONEY' ELSE 'ESPECE' END
FROM numerotes n
JOIN "User" u ON u."id" = 'fictif-agent-' || (1 + (n.h + n.num) % 4);

UPDATE "MotoRegistration" r SET "dernierPaiement" = p.dernier
FROM (SELECT "motoId", max("datePaiement") AS dernier FROM "MotoPayment" WHERE "id" LIKE 'fictif-%' GROUP BY 1) p
WHERE r."id" = p."motoId";

-- ─── Clôtures de caisse : chaque jour passé, calculées sur les encaissements comme l'application ─
-- Validées, sauf hier et avant-hier (à valider par le régisseur) ; caisse du jour ouverte ; quelques écarts.
WITH encaissements AS (
  SELECT "agentId", "createdAt" AS d, "montant" FROM "Transaction" WHERE "statut" = 'PAYE' AND "id" LIKE 'fictif-%'
  UNION ALL SELECT "agentId", "datePaiement", "montant" FROM "MarketPayment" WHERE "statut" = 'PAYE' AND "id" LIKE 'fictif-%'
  UNION ALL SELECT "agentId", "datePaiement", "montant" FROM "MotoPayment" WHERE "statut" = 'PAYE' AND "id" LIKE 'fictif-%'
  UNION ALL SELECT "encaissePar", "encaisseLe", "montant" FROM "EtatCivilRequest" WHERE "statut" = 'DELIVREE' AND "id" LIKE 'fictif-%'
  UNION ALL SELECT "encaissePar", "encaisseLe", "montant" FROM "UrbanismeCase" WHERE "statut" = 'VALIDE' AND "id" LIKE 'fictif-%'
),
journees AS (
  SELECT "agentId", d::date AS jour, sum("montant") AS total, count(*)::int AS nombre
  FROM encaissements WHERE d < current_date GROUP BY 1, 2
),
clotures AS (
  SELECT j.*, CASE WHEN pg_temp.fictif_h('ecart-' || j."agentId" || j.jour) % 20 = 0 OR (j.jour = current_date - 1 AND j."agentId" = 'fictif-agent-4')
                   THEN -(ARRAY[100, 200, 500, 1000])[1 + pg_temp.fictif_h('montant-' || j."agentId" || j.jour) % 4] ELSE 0 END AS ecart,
         j.jour < current_date - 2 AS validee
  FROM journees j
)
INSERT INTO "CashClosure" ("id", "jour", "agentId", "montantAttendu", "montantCompte", "ecart", "nombre", "observations",
                           "statut", "cloturePar", "validePar", "valideLe", "createdAt", "updatedAt")
SELECT 'fictif-cloture-' || c."agentId" || '-' || c.jour, c.jour, c."agentId", c.total, c.total + c.ecart, c.ecart, c.nombre,
       CASE WHEN c.ecart <> 0 THEN 'Erreur de rendu de monnaie' END,
       CASE WHEN c.validee THEN 'VALIDEE' ELSE 'CLOTUREE' END, u."prenom" || ' ' || u."nom",
       CASE WHEN c.validee THEN COALESCE((SELECT "prenom" || ' ' || "nom" FROM "User" WHERE "role" = 'REGISSEUR' AND "isActive" AND "id" NOT LIKE 'fictif-%'
                                          ORDER BY "createdAt" LIMIT 1), 'Régisseur') END, CASE WHEN c.validee THEN c.jour + interval '1 day 9 hours' END,
       c.jour + time '18:00', c.jour + time '18:00'
FROM clotures c JOIN "User" u ON u."id" = c."agentId"
-- Un vrai compte agent qui a déjà clôturé ce jour-là garde sa vraie clôture.
ON CONFLICT ("jour", "agentId") DO NOTHING;

-- ─── Budget : lignes de l'année et demandes (en attente, approuvées, rejetée) ───────────────────
-- Une ligne au même code qu'une vraie ligne de l'année est laissée de côté (la vraie reste intacte).
INSERT INTO "BudgetLine" ("id", "code", "libelle", "description", "prevu", "depense", "year", "createdAt", "updatedAt")
SELECT 'fictif-budget-' || l.code, l.code, l.libelle, l.description, l.prevu,
       round(l.prevu * l.taux * (current_date - date_trunc('year', current_date)::date) / 366.0 / 1000) * 1000,
       extract(year FROM current_date)::int, date_trunc('year', now()), now()
FROM (VALUES ('FONC', 'Fonctionnement général', 'Charges courantes de la mairie', 12000000, 0.96),
             ('PERS', 'Personnel', 'Salaires et indemnités', 18000000, 1.0),
             ('VOIR', 'Voirie et assainissement', 'Entretien des pistes et drainage', 9500000, 0.72),
             ('EDUC', 'Éducation', 'Écoles et fournitures', 6000000, 0.85),
             ('SANT', 'Santé', 'Poste de santé et médicaments', 5500000, 0.8),
             ('EQUI', 'Équipements municipaux', 'Matériel et maintenance', 7000000, 0.55),
             ('JEUN', 'Jeunesse et sports', 'Formations et tournois', 2500000, 0.6)) AS l(code, libelle, description, prevu, taux)
ON CONFLICT ("code", "year") DO NOTHING;

INSERT INTO "BudgetRequest" ("id", "service", "description", "montant", "statut", "motif", "year", "requestedById", "approvedById", "createdAt", "updatedAt")
SELECT 'fictif-demande-' || d.i, d.service, d.description, d.montant, d.statut, d.motif, extract(year FROM current_date)::int,
       (SELECT "id" FROM "User" WHERE "role" = 'SERVICE_FINANCES' AND "isActive" ORDER BY "createdAt" LIMIT 1),
       CASE WHEN d.statut <> 'EN_ATTENTE' THEN (SELECT "id" FROM "User" WHERE "role" = 'SUPER_ADMIN' AND "isActive" ORDER BY "createdAt" LIMIT 1) END,
       GREATEST(date_trunc('year', now()), now() - d.jours * interval '1 day'), GREATEST(date_trunc('year', now()), now() - d.jours * interval '1 day')
FROM (VALUES (1, 'Service technique', 'Réparation de la piste d’Abéné', 1850000, 'EN_ATTENTE', NULL, 1),
             (2, 'Poste de santé', 'Réfrigérateur pour vaccins', 620000, 'EN_ATTENTE', NULL, 2),
             (3, 'École de Diannah', 'Tables-bancs (40 unités)', 980000, 'EN_ATTENTE', NULL, 3),
             (4, 'Marché central', 'Réparation des toilettes publiques', 450000, 'EN_ATTENTE', NULL, 4),
             (5, 'Cabinet du maire', 'Fournitures de bureau', 185000, 'APPROUVE', NULL, 25),
             (6, 'Service technique', 'Groupe électrogène', 1200000, 'APPROUVE', NULL, 43),
             (7, 'État civil', 'Registres et armoire sécurisée', 340000, 'APPROUVE', NULL, 61),
             (8, 'Jeunesse et sports', 'Tournoi inter-quartiers', 300000, 'APPROUVE', NULL, 79),
             (9, 'Cabinet du maire', 'Achat d’un véhicule', 9500000, 'REJETE', 'Dépense non prévue au budget voté', 97))
     AS d(i, service, description, montant, statut, motif, jours);

-- ─── Suivi : journal d'audit, incidents, notifications ──────────────────────────────────────────
INSERT INTO "AuditLog" ("id", "userId", "userName", "role", "action", "module", "details", "status", "ipAddress", "year", "timestamp")
SELECT 'fictif-audit-' || i, u."id", u."prenom" || ' ' || u."nom", u."role", g.action, g.module, g.details, g.status,
       '10.0.0.' || (2 + i % 58), extract(year FROM now())::int, GREATEST(date_trunc('year', now()), now() - (i * 2.7) * interval '1 hour')
FROM generate_series(1, 180) AS i
JOIN "User" u ON u."id" = (ARRAY['fictif-agent-1', 'fictif-agent-2', 'fictif-agent-3', 'fictif-agent-4', 'fictif-quai-1', 'fictif-civil-1'])[1 + i % 6]
JOIN (VALUES (0, 'Connexion', 'Authentification', 'Connexion réussie', 'success'), (1, 'Création transaction', 'Transactions', 'Ticket enregistré', 'success'),
             (2, 'Clôture de caisse', 'Caisse', 'Caisse du jour clôturée', 'success'), (3, 'Création transaction', 'Transactions', 'Ticket enregistré', 'success'),
             (4, 'Annulation transaction', 'Transactions', 'Ticket annulé : erreur de saisie', 'warning'),
             (5, 'Échec de connexion', 'Authentification', 'Mot de passe incorrect', 'error'), (6, 'Export', 'Rapports', 'Export du journal des recettes', 'success'))
     AS g(k, action, module, details, status) ON g.k = (i * 5) % 7;

INSERT INTO "Incident" ("id", "signature", "source", "lieu", "message", "requestId", "userId", "userName", "role", "occurrences",
                        "premiereFois", "derniereFois", "statut", "note", "traitePar", "traiteLe")
SELECT 'fictif-incident-' || v.i, 'fictif-' || v.i, v.source, v.lieu, v.message, NULL, NULL, 'Mariama Diédhiou', 'AGENT', v.occurrences,
       now() - (v.i + 3) * interval '1 day', now() - (v.i * 2 + 1) * interval '1 hour', v.statut,
       CASE WHEN v.statut = 'traite' THEN 'Corrigé : délai d’attente augmenté' END, CASE WHEN v.statut = 'traite' THEN 'Super administrateur' END,
       CASE WHEN v.statut = 'traite' THEN now() - interval '1 day' END
FROM (VALUES (1, 'navigateur', '/recettes', 'Connexion au serveur perdue pendant l’enregistrement', 'nouveau', 4),
             (2, 'serveur', 'GET /api/v1/exports/report-data', 'Délai dépassé pendant la préparation du rapport', 'en_cours', 2),
             (3, 'navigateur', '/motos', 'Photo trop lourde refusée', 'nouveau', 7),
             (4, 'serveur', 'POST /api/v1/transactions', 'Base de données momentanément indisponible', 'traite', 1))
     AS v(i, source, lieu, message, statut, occurrences);

-- Notifications pour les vrais comptes, selon leur rôle (retirées avec le reste : identifiant « fictif-notif-… »).
INSERT INTO "AppNotification" ("id", "userId", "type", "titre", "message", "montant", "contribuable", "agent", "lu", "readAt", "year", "createdAt", "updatedAt")
SELECT 'fictif-notif-' || u."id" || '-' || n.k, u."id", n.type, n.titre, n.message, NULL, NULL, NULL, n.lu, CASE WHEN n.lu THEN now() END,
       extract(year FROM now())::int, now() - n.heures * interval '1 hour', now() - n.heures * interval '1 hour'
FROM "User" u
JOIN (VALUES (1, 'ADMIN,SUPER_ADMIN,REGISSEUR', 'alerte', 'Motos en retard', 'Plusieurs motos n’ont pas payé leur cotisation du mois.', 2, false),
             (2, 'ADMIN,SUPER_ADMIN,REGISSEUR', 'alerte', 'Dossiers d''urbanisme à valider', 'Des dossiers déposés attendent une validation.', 1, false),
             (3, 'ADMIN,SUPER_ADMIN,REGISSEUR', 'info', 'Clôtures à valider', 'Des caisses d’hier attendent la validation du régisseur.', 9, false),
             (4, 'ADMIN,SUPER_ADMIN,REGISSEUR', 'succes', 'Rapport mensuel prêt', 'Les recettes du mois dernier sont consolidées.', 60, true),
             (5, 'SERVICE_FINANCES', 'info', 'Demandes en attente', '4 demandes budgétaires attendent une décision.', 5, false),
             (6, 'ETAT_CIVIL', 'info', 'Demandes à traiter', 'Des demandes d’actes attendent votre traitement.', 4, false),
             (7, 'QUAI_PECHE', 'info', 'Commissions à valider', 'Des pesées du jour attendent leur validation.', 4, false),
             (8, 'AGENT', 'info', 'Caisse à clôturer', 'Pensez à clôturer votre caisse ce soir.', 3, false))
     AS n(k, roles, type, titre, message, heures, lu) ON u."role"::text = ANY (string_to_array(n.roles, ','))
WHERE u."isActive" AND u."id" NOT LIKE 'fictif-%';

-- ─── Identifiants au format UUID ───────────────────────────────────────────────────────────────
-- Le serveur n'accepte qu'un UUID comme identifiant de fiche (payer une moto, valider un dossier, une caisse…).
-- Chaque « fictif-… » devient un UUID valide au préfixe fixe « f1c71f00-0000-4000-8000- », que donnees-fictives-retirer.sql
-- reconnaît (un UUID aléatoire réel n'a aucune chance de l'avoir). Les clés étrangères suivent (ON UPDATE CASCADE).
CREATE OR REPLACE FUNCTION pg_temp.fictif_uuid(ancien text) RETURNS text LANGUAGE sql IMMUTABLE AS
  $$ SELECT 'f1c71f00-0000-4000-8000-' || substr(md5(ancien), 1, 12) $$;
UPDATE "EtatCivilRequest" SET "encaissePar" = pg_temp.fictif_uuid("encaissePar") WHERE "encaissePar" LIKE 'fictif-%';
UPDATE "UrbanismeCase"    SET "encaissePar" = pg_temp.fictif_uuid("encaissePar") WHERE "encaissePar" LIKE 'fictif-%';
UPDATE "User"         SET "id" = pg_temp.fictif_uuid("id") WHERE "id" LIKE 'fictif-%';
UPDATE "Contribuable" SET "id" = pg_temp.fictif_uuid("id") WHERE "id" LIKE 'fictif-%';
UPDATE "Transaction" SET "id" = pg_temp.fictif_uuid("id") WHERE "id" LIKE 'fictif-%';
UPDATE "CashClosure" SET "id" = pg_temp.fictif_uuid("id") WHERE "id" LIKE 'fictif-%';
UPDATE "EtatCivilRequest" SET "id" = pg_temp.fictif_uuid("id") WHERE "id" LIKE 'fictif-%';
UPDATE "UrbanismeCase" SET "id" = pg_temp.fictif_uuid("id") WHERE "id" LIKE 'fictif-%';
UPDATE "Fisherman" SET "id" = pg_temp.fictif_uuid("id") WHERE "id" LIKE 'fictif-%';
UPDATE "FishingBoat" SET "id" = pg_temp.fictif_uuid("id") WHERE "id" LIKE 'fictif-%';
UPDATE "FishCommission" SET "id" = pg_temp.fictif_uuid("id") WHERE "id" LIKE 'fictif-%';
UPDATE "RefrigeratedTruck" SET "id" = pg_temp.fictif_uuid("id") WHERE "id" LIKE 'fictif-%';
UPDATE "ShippingExpedition" SET "id" = pg_temp.fictif_uuid("id") WHERE "id" LIKE 'fictif-%';
UPDATE "MarketPlace" SET "id" = pg_temp.fictif_uuid("id") WHERE "id" LIKE 'fictif-%';
UPDATE "MarketPayment" SET "id" = pg_temp.fictif_uuid("id") WHERE "id" LIKE 'fictif-%';
UPDATE "MotoRegistration" SET "id" = pg_temp.fictif_uuid("id") WHERE "id" LIKE 'fictif-%';
UPDATE "MotoPayment" SET "id" = pg_temp.fictif_uuid("id") WHERE "id" LIKE 'fictif-%';
UPDATE "BudgetLine" SET "id" = pg_temp.fictif_uuid("id") WHERE "id" LIKE 'fictif-%';
UPDATE "BudgetRequest" SET "id" = pg_temp.fictif_uuid("id") WHERE "id" LIKE 'fictif-%';
UPDATE "AuditLog" SET "id" = pg_temp.fictif_uuid("id") WHERE "id" LIKE 'fictif-%';
UPDATE "Incident" SET "id" = pg_temp.fictif_uuid("id") WHERE "id" LIKE 'fictif-%';
UPDATE "AppNotification" SET "id" = pg_temp.fictif_uuid("id") WHERE "id" LIKE 'fictif-%';
