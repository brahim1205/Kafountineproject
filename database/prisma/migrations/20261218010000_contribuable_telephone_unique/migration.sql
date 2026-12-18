-- Un téléphone ne désigne qu'un contribuable. La comparaison est celle de l'application (Telephone.cle,
-- Sql.cleTelephone) : chiffres seuls, sans « 00 » ni indicatif 221 devant un numéro à 9 chiffres. Ainsi
-- « 77 123 45 67 » et « +221 771234567 » se heurtent. Le service le vérifie déjà avant d'écrire ; l'index
-- tranche quand deux enregistrements simultanés passent tous deux ce contrôle.
-- Un numéro dont la clé est vide n'entre pas dans l'index (la validation l'interdit déjà).
-- Index sur expression : Prisma ne sait pas le décrire dans schema.prisma, il n'existe qu'ici.
-- Production vérifiée sans doublon le 2026-12-18 (workflow « Doublons téléphone »).
CREATE UNIQUE INDEX "Contribuable_telephone_cle_key" ON "Contribuable" (
  (regexp_replace(regexp_replace(regexp_replace("telephone", '[^0-9]', '', 'g'), '^00', ''), '^221([0-9]{9})$', '\1'))
) WHERE regexp_replace(regexp_replace(regexp_replace("telephone", '[^0-9]', '', 'g'), '^00', ''), '^221([0-9]{9})$', '\1') <> '';
