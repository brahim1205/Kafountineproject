-- Retire TOUTES les données fictives de démonstration : tout ce qui porte un identifiant « fictif-… », et ce qui
-- s'y rattache (ligne créée pendant la démonstration sur un contribuable ou par un agent fictif).
-- Aucune donnée réelle n'a un tel identifiant (les vrais identifiants sont des UUID ou des codes métier).
-- Lancé dans la transaction ouverte par scripts/donnees-fictives.sh.

DELETE FROM "AppNotification"    WHERE "id" ~ '^(fictif-|f1c71f00-0000-4000-8000-)';
DELETE FROM "AuditLog"           WHERE "id" ~ '^(fictif-|f1c71f00-0000-4000-8000-)';
DELETE FROM "Incident"           WHERE "id" ~ '^(fictif-|f1c71f00-0000-4000-8000-)';
DELETE FROM "BudgetRequest"      WHERE "id" ~ '^(fictif-|f1c71f00-0000-4000-8000-)';
DELETE FROM "BudgetLine"         WHERE "id" ~ '^(fictif-|f1c71f00-0000-4000-8000-)';
DELETE FROM "ShippingExpedition" WHERE "id" ~ '^(fictif-|f1c71f00-0000-4000-8000-)' OR "camionId" ~ '^(fictif-|f1c71f00-0000-4000-8000-)' OR "transactionId" ~ '^(fictif-|f1c71f00-0000-4000-8000-)';
DELETE FROM "RefrigeratedTruck"  WHERE "id" ~ '^(fictif-|f1c71f00-0000-4000-8000-)';
DELETE FROM "FishCommission"     WHERE "id" ~ '^(fictif-|f1c71f00-0000-4000-8000-)' OR "pecheurId" ~ '^(fictif-|f1c71f00-0000-4000-8000-)';
DELETE FROM "FishingBoat"        WHERE "id" ~ '^(fictif-|f1c71f00-0000-4000-8000-)' OR "pecheurId" ~ '^(fictif-|f1c71f00-0000-4000-8000-)';
DELETE FROM "Fisherman"          WHERE "id" ~ '^(fictif-|f1c71f00-0000-4000-8000-)';
DELETE FROM "MarketPayment"      WHERE "id" ~ '^(fictif-|f1c71f00-0000-4000-8000-)' OR "placeId" ~ '^(fictif-|f1c71f00-0000-4000-8000-)' OR "agentId" ~ '^(fictif-|f1c71f00-0000-4000-8000-)';
DELETE FROM "MarketPlace"        WHERE "id" ~ '^(fictif-|f1c71f00-0000-4000-8000-)';
DELETE FROM "EtatCivilRequest"   WHERE "id" ~ '^(fictif-|f1c71f00-0000-4000-8000-)' OR "contribuableId" ~ '^(fictif-|f1c71f00-0000-4000-8000-)' OR "agentId" ~ '^(fictif-|f1c71f00-0000-4000-8000-)' OR "encaissePar" ~ '^(fictif-|f1c71f00-0000-4000-8000-)';
DELETE FROM "UrbanismeCase"      WHERE "id" ~ '^(fictif-|f1c71f00-0000-4000-8000-)' OR "contribuableId" ~ '^(fictif-|f1c71f00-0000-4000-8000-)' OR "agentId" ~ '^(fictif-|f1c71f00-0000-4000-8000-)' OR "encaissePar" ~ '^(fictif-|f1c71f00-0000-4000-8000-)';
DELETE FROM "MotoPayment"        WHERE "id" ~ '^(fictif-|f1c71f00-0000-4000-8000-)' OR "motoId" ~ '^(fictif-|f1c71f00-0000-4000-8000-)' OR "agentId" ~ '^(fictif-|f1c71f00-0000-4000-8000-)';
DELETE FROM "MotoHolderChange"   WHERE "motoId" ~ '^(fictif-|f1c71f00-0000-4000-8000-)';
DELETE FROM "MotoRegistration"   WHERE "id" ~ '^(fictif-|f1c71f00-0000-4000-8000-)' OR "proprietaireId" ~ '^(fictif-|f1c71f00-0000-4000-8000-)' OR "conducteurId" ~ '^(fictif-|f1c71f00-0000-4000-8000-)';
DELETE FROM "CashClosure"        WHERE "id" ~ '^(fictif-|f1c71f00-0000-4000-8000-)' OR "agentId" ~ '^(fictif-|f1c71f00-0000-4000-8000-)';
DELETE FROM "Transaction"        WHERE "id" ~ '^(fictif-|f1c71f00-0000-4000-8000-)' OR "agentId" ~ '^(fictif-|f1c71f00-0000-4000-8000-)' OR "contribuableId" ~ '^(fictif-|f1c71f00-0000-4000-8000-)';
DELETE FROM "Contribuable"       WHERE "id" ~ '^(fictif-|f1c71f00-0000-4000-8000-)';
DELETE FROM "User"               WHERE "id" ~ '^(fictif-|f1c71f00-0000-4000-8000-)';
