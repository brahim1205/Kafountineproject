-- Contribuables qui partagent un même téléphone, comparé comme le fait l'application (Telephone.cle,
-- Sql.cleTelephone) : chiffres seuls, sans « 00 » ni indicatif 221 devant un numéro à 9 chiffres.
-- Lecture seule. Ne sort ni nom ni numéro : le dépôt est public, ses journaux aussi.
BEGIN TRANSACTION READ ONLY;

-- Ligne de synthèse : RESUME|fiches|fiches sans chiffre|groupes en double|fiches en trop
WITH cles AS (
  SELECT regexp_replace(regexp_replace(regexp_replace("telephone", '[^0-9]', '', 'g'), '^00', ''), '^221([0-9]{9})$', '\1') AS cle
  FROM "Contribuable"
), doubles AS (
  SELECT count(*) AS n FROM cles WHERE cle <> '' GROUP BY cle HAVING count(*) > 1
)
SELECT 'RESUME',
       (SELECT count(*) FROM cles),
       (SELECT count(*) FROM cles WHERE cle = ''),
       (SELECT count(*) FROM doubles),
       (SELECT coalesce(sum(n - 1), 0) FROM doubles);

-- Une ligne par fiche en double : FICHE|groupe|id|créée le|active|transactions|état civil|urbanisme|places|motos
WITH cles AS (
  SELECT "id", "createdAt", "isActive",
         regexp_replace(regexp_replace(regexp_replace("telephone", '[^0-9]', '', 'g'), '^00', ''), '^221([0-9]{9})$', '\1') AS cle
  FROM "Contribuable"
), groupes AS (
  SELECT cle, row_number() OVER (ORDER BY min("createdAt"), cle) AS groupe
  FROM cles WHERE cle <> '' GROUP BY cle HAVING count(*) > 1
)
SELECT 'FICHE', g.groupe, c."id", to_char(c."createdAt", 'YYYY-MM-DD'), c."isActive",
       (SELECT count(*) FROM "Transaction" t WHERE t."contribuableId" = c."id"),
       (SELECT count(*) FROM "EtatCivilRequest" e WHERE e."contribuableId" = c."id"),
       (SELECT count(*) FROM "UrbanismeCase" u WHERE u."contribuableId" = c."id"),
       (SELECT count(*) FROM "MarketPlace" p WHERE p."occupantId" = c."id"),
       (SELECT count(*) FROM "MotoRegistration" m WHERE m."proprietaireId" = c."id" OR m."conducteurId" = c."id")
FROM cles c JOIN groupes g USING (cle)
ORDER BY g.groupe, c."createdAt";

ROLLBACK;
