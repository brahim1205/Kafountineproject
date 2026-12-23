-- Retire TOUTES les données fictives de démonstration : tout ce qui porte un identifiant « fictif-… », et ce qui
-- s'y rattache (ligne créée pendant la démonstration sur un contribuable ou par un agent fictif).
-- Aucune donnée réelle n'a un tel identifiant (les vrais identifiants sont des UUID ou des codes métier).
-- Lancé dans la transaction ouverte par scripts/donnees-fictives.sh.

DELETE FROM "AppNotification"    WHERE "id" LIKE 'fictif-%';
DELETE FROM "AuditLog"           WHERE "id" LIKE 'fictif-%';
DELETE FROM "Incident"           WHERE "id" LIKE 'fictif-%';
DELETE FROM "BudgetRequest"      WHERE "id" LIKE 'fictif-%';
DELETE FROM "BudgetLine"         WHERE "id" LIKE 'fictif-%';
DELETE FROM "ShippingExpedition" WHERE "id" LIKE 'fictif-%' OR "camionId" LIKE 'fictif-%' OR "transactionId" LIKE 'fictif-%';
DELETE FROM "RefrigeratedTruck"  WHERE "id" LIKE 'fictif-%';
DELETE FROM "FishCommission"     WHERE "id" LIKE 'fictif-%' OR "pecheurId" LIKE 'fictif-%';
DELETE FROM "FishingBoat"        WHERE "id" LIKE 'fictif-%' OR "pecheurId" LIKE 'fictif-%';
DELETE FROM "Fisherman"          WHERE "id" LIKE 'fictif-%';
DELETE FROM "MarketPayment"      WHERE "id" LIKE 'fictif-%' OR "placeId" LIKE 'fictif-%' OR "agentId" LIKE 'fictif-%';
DELETE FROM "MarketPlace"        WHERE "id" LIKE 'fictif-%';
DELETE FROM "EtatCivilRequest"   WHERE "id" LIKE 'fictif-%' OR "contribuableId" LIKE 'fictif-%' OR "agentId" LIKE 'fictif-%' OR "encaissePar" LIKE 'fictif-%';
DELETE FROM "UrbanismeCase"      WHERE "id" LIKE 'fictif-%' OR "contribuableId" LIKE 'fictif-%' OR "agentId" LIKE 'fictif-%' OR "encaissePar" LIKE 'fictif-%';
DELETE FROM "MotoPayment"        WHERE "id" LIKE 'fictif-%' OR "motoId" LIKE 'fictif-%' OR "agentId" LIKE 'fictif-%';
DELETE FROM "MotoHolderChange"   WHERE "motoId" LIKE 'fictif-%';
DELETE FROM "MotoRegistration"   WHERE "id" LIKE 'fictif-%' OR "proprietaireId" LIKE 'fictif-%' OR "conducteurId" LIKE 'fictif-%';
DELETE FROM "CashClosure"        WHERE "id" LIKE 'fictif-%' OR "agentId" LIKE 'fictif-%';
DELETE FROM "Transaction"        WHERE "id" LIKE 'fictif-%' OR "agentId" LIKE 'fictif-%' OR "contribuableId" LIKE 'fictif-%';
DELETE FROM "Contribuable"       WHERE "id" LIKE 'fictif-%';
DELETE FROM "User"               WHERE "id" LIKE 'fictif-%';
