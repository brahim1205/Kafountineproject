-- Retire TOUTES les données fictives de démonstration : tout ce qui porte un identifiant « fictif-… ».
-- Aucune donnée réelle n'a un tel identifiant (les vrais identifiants sont des UUID ou des codes métier).
-- Lancé dans la transaction ouverte par scripts/donnees-fictives.sh.

DELETE FROM "MotoPayment"      WHERE "id" LIKE 'fictif-%' OR "motoId" LIKE 'fictif-%' OR "agentId" LIKE 'fictif-%';
DELETE FROM "MotoHolderChange" WHERE "motoId" LIKE 'fictif-%';
DELETE FROM "MotoRegistration" WHERE "id" LIKE 'fictif-%' OR "proprietaireId" LIKE 'fictif-%';
DELETE FROM "CashClosure"      WHERE "id" LIKE 'fictif-%' OR "agentId" LIKE 'fictif-%';
DELETE FROM "Transaction"      WHERE "id" LIKE 'fictif-%' OR "agentId" LIKE 'fictif-%' OR "contribuableId" LIKE 'fictif-%';
DELETE FROM "Contribuable"     WHERE "id" LIKE 'fictif-%';
DELETE FROM "User"             WHERE "id" LIKE 'fictif-%';
