-- Données FICTIVES pour le tableau de bord du régisseur (démonstration, soutenance).
-- Tout porte un identifiant « fictif-… » (jamais affiché) : donnees-fictives-retirer.sql les
-- supprime toutes, sans toucher aux données réelles. Les dates partent du jour courant : relancer
-- l'insertion le jour d'une démonstration remet « Enregistré aujourd'hui » à jour.
-- Lancé dans la transaction ouverte par scripts/donnees-fictives.sh, juste après donnees-fictives-retirer.sql.

-- 4 agents de terrain fictifs. Le mot de passe « ! » n'est pas une empreinte bcrypt : connexion impossible.
INSERT INTO "User" ("id", "email", "password", "nom", "prenom", "role", "telephone", "isActive", "createdAt", "updatedAt")
-- Domaine « .invalid » (réservé, RFC 2606) : aucun courriel ne peut partir vers une vraie boîte.
SELECT 'fictif-agent-' || a.i, a.courriel || '@kafountine.invalid', '!', a.nom, a.prenom, 'AGENT', NULL, true, now(), now()
FROM (VALUES (1, 'Mariama', 'Diédhiou', 'm.diedhiou'), (2, 'Ousseynou', 'Sané', 'o.sane'),
             (3, 'Aïssatou', 'Badji', 'a.badji'), (4, 'Babacar', 'Coly', 'b.coly')) AS a(i, prenom, nom, courriel);

-- 8 contribuables fictifs. Indicatif « 00 », qui n'existe pas au Sénégal : aucun vrai numéro ne peut coïncider.
INSERT INTO "Contribuable" ("id", "nin", "nom", "prenom", "dateNaiss", "lieuNaiss", "adresse", "telephone", "typeContribuable", "isActive", "createdAt", "updatedAt")
SELECT 'fictif-contrib-' || c.i, NULL, c.nom, c.prenom, DATE '1990-01-01', 'Kafountine', c.quartier,
       '+221 00 000 00 0' || c.i, 'PARTICULIER', true, now(), now()
FROM (VALUES (1, 'Fatoumata', 'Diatta', 'Kafountine Escale'), (2, 'Ibrahima', 'Manga', 'Abéné'),
             (3, 'Khady', 'Tendeng', 'Kassoumaye'), (4, 'Moussa', 'Goudiaby', 'Albadar'),
             (5, 'Ndeye', 'Sagna', 'Kafountine Escale'), (6, 'Cheikh', 'Bassène', 'Diannah'),
             (7, 'Awa', 'Diémé', 'Abéné'), (8, 'Pape', 'Mendy', 'Kabadio')) AS c(i, prenom, nom, quartier);

-- Recettes : 3 à 6 tickets par agent et par jour, du début du mois (au moins 7 jours en arrière) à aujourd'hui.
-- Les tarifs viennent du catalogue en base, pour rester cohérents avec les paramètres.
WITH tarifs AS (
  SELECT row_number() OVER (ORDER BY "nom") - 1 AS k, count(*) OVER () AS n, "categoryId" AS categorie, "nom", "tarif"
  FROM "MunicipalTariffItem"
  WHERE "isActive" AND "nom" IN ('Etals - Grand etalage', 'Etals - Petit etalage', 'Etals - Poissonnerie (etalage)',
                                 'Transport sable - Camion 8 m3', 'Transport poisson - Moto chargeant poisson',
                                 'Taxe ordures menageres - Boutique simple')
),
jours AS (
  SELECT d::date AS jour
  FROM generate_series(LEAST(date_trunc('month', current_date), current_date - 7), current_date, interval '1 day') AS d
),
lignes AS (
  SELECT j.jour, a.i AS agent, r.i AS rang, abs(hashtext(j.jour::text || '-' || a.i || '-' || r.i)) AS h
  FROM jours j
  CROSS JOIN generate_series(1, 4) AS a(i)
  CROSS JOIN generate_series(1, 6) AS r(i)
  WHERE r.i <= 3 + (extract(day FROM j.jour)::int * 7 + a.i * 3) % 4
),
tickets AS (
  SELECT l.*, t.categorie, t."nom" AS service, t."tarif",
         CASE WHEN t."tarif" >= 1000 THEN 1 + l.h % 3 ELSE 5 + l.h % 16 END AS quantite,
         row_number() OVER (ORDER BY l.jour, l.agent, l.rang) AS num,
         CASE WHEN l.jour = current_date
              THEN GREATEST(current_date::timestamp, localtimestamp - (l.h % 180) * interval '1 minute')
              ELSE l.jour + time '08:00' + (l.h % 540) * interval '1 minute' END AS d
  FROM lignes l
  JOIN tarifs t ON t.k = l.h % t.n
)
INSERT INTO "Transaction" ("id", "numero", "contribuableId", "agentId", "categorie", "service", "quantite", "tarifUnitaire",
                           "montant", "modePaiement", "statut", "date", "year", "createdAt", "updatedAt")
SELECT 'fictif-tx-' || num,
       -- Préfixe « TK », qu'aucune série réelle n'emploie : le compteur des vrais numéros (TX-…) n'en tient pas compte.
       'TK-' || extract(year FROM jour)::int || '-' || lpad(num::text, 4, '0'),
       'fictif-contrib-' || (1 + h % 8),
       'fictif-agent-' || agent,
       categorie, service, quantite, "tarif", "tarif" * quantite,
       CASE WHEN h % 5 = 0 THEN 'MOBILE_MONEY' ELSE 'ESPECE' END,
       'PAYE', d, extract(year FROM jour)::int, d, d  -- la caisse date les tickets par « createdAt » : même heure que le ticket
FROM tickets;

-- Caisses d'hier, clôturées par les agents et en attente de validation par le régisseur (une avec un écart).
INSERT INTO "CashClosure" ("id", "jour", "agentId", "montantAttendu", "montantCompte", "ecart", "nombre", "observations",
                           "statut", "cloturePar", "createdAt", "updatedAt")
SELECT 'fictif-cloture-' || u."id", current_date - 1, u."id", s.total,
       s.total - CASE WHEN u."id" = 'fictif-agent-4' THEN 500 ELSE 0 END,
       CASE WHEN u."id" = 'fictif-agent-4' THEN -500 ELSE 0 END,
       s.nombre, CASE WHEN u."id" = 'fictif-agent-4' THEN 'Écart de 500 FCFA constaté au comptage' ELSE 'RAS' END, 'CLOTUREE', u."prenom" || ' ' || u."nom", now(), now()
FROM "User" u
CROSS JOIN LATERAL (
  SELECT COALESCE(sum(t."montant"), 0) AS total, count(*)::int AS nombre
  FROM "Transaction" t
  WHERE t."agentId" = u."id" AND t."createdAt" >= current_date - 1 AND t."createdAt" < current_date
) s
WHERE u."id" LIKE 'fictif-agent-%';

-- 6 motos fictives : 3 en retard de paiement, 3 à jour avec leur cotisation du mois.
INSERT INTO "MotoRegistration" ("id", "matricule", "marque", "modele", "annee", "couleur", "proprietaireId", "conducteurId",
                                "permis", "statut", "photo", "enRetard", "montantPenalite", "prochainPaiement",
                                "dernierPaiement", "year", "createdAt", "updatedAt")
SELECT 'fictif-moto-' || i, 'ZG-9' || lpad(i::text, 3, '0') || '-D', (ARRAY['Bajaj', 'Haojue', 'TVS'])[1 + i % 3], 'Star 125', 2022, NULL,
       'fictif-contrib-' || i, 'fictif-contrib-' || (9 - i), NULL, 'ACTIVE', NULL, false, 10000,
       CASE WHEN i <= 3 THEN current_date - i * 10 ELSE current_date + 20 END,
       CASE WHEN i <= 3 THEN current_date - i * 10 - 30 ELSE current_date - 10 END,
       extract(year FROM current_date)::int, now(), now()
FROM generate_series(1, 6) AS i;

INSERT INTO "MotoPayment" ("id", "motoId", "montant", "reference", "statut", "datePaiement", "mois", "numeroRecu", "agent",
                           "year", "createdAt", "updatedAt", "type", "agentId", "modePaiement")
SELECT 'fictif-motopay-' || i, 'fictif-moto-' || i, 2000, NULL, 'PAYE', (current_date - 10) + time '10:30',
       (ARRAY['janvier', 'février', 'mars', 'avril', 'mai', 'juin', 'juillet', 'août', 'septembre', 'octobre', 'novembre', 'décembre'])[extract(month FROM current_date)::int] || ' ' || extract(year FROM current_date)::int, 'RM-' || extract(year FROM current_date)::int || '-' || lpad(i::text, 5, '0'), u."prenom" || ' ' || u."nom",
       extract(year FROM current_date)::int, (current_date - 10) + time '10:30', (current_date - 10) + time '10:30',
       'COTISATION', u."id", 'ESPECE'
FROM generate_series(4, 6) AS i
JOIN "User" u ON u."id" = 'fictif-agent-' || (i - 2);
