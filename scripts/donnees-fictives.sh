#!/usr/bin/env bash
# Données fictives de démonstration pour tous les tableaux de bord.
#   bash scripts/donnees-fictives.sh apercu    comptages, puis essai complet annulé (ROLLBACK) : rien n'est modifié
#   bash scripts/donnees-fictives.sh inserer   sauvegarde, puis retire et recrée les données fictives (dates du jour)
#   bash scripts/donnees-fictives.sh retirer   sauvegarde, puis retire toutes les données fictives
# Sur le serveur, le workflow « Données fictives » copie ce script et les fichiers scripts/sql/donnees-fictives-*.sql.
# Tout ce qui est fictif porte un identifiant « fictif-… » : voir scripts/sql/donnees-fictives-inserer.sql et -retirer.sql.
# Les sorties ne contiennent que des comptages (journaux GitHub publics : aucune donnée personnelle).
set -Eeuo pipefail

MODE=${1:-}
SQL_DIR=${SQL_DIR:-$(cd "$(dirname "$0")" && pwd)/sql}
APP_DIR=${APP_DIR:-/opt/kafontine}
die() { printf 'ERREUR : %s\n' "$*" >&2; exit 1; }

case $MODE in apercu|inserer|retirer) ;; *) die "usage : $0 apercu|inserer|retirer" ;; esac
[[ -f $SQL_DIR/donnees-fictives-inserer.sql && -f $SQL_DIR/donnees-fictives-retirer.sql ]] || die "scripts SQL introuvables dans $SQL_DIR"

# Accès à la base : conteneur de production par défaut, PSQL/PG_DUMP pour un essai local.
if [[ -z ${PSQL:-} ]]; then
  cd "$APP_DIR"
  compose=(docker compose --env-file .env.prod -f docker-compose.prod.yml)
  PSQL="${compose[*]} exec -T postgres sh -c 'psql -v ON_ERROR_STOP=1 -X -q -U \"\$POSTGRES_USER\" -d \"\$POSTGRES_DB\" \"\$@\"' psql"
  PG_DUMP="${compose[*]} exec -T postgres sh -c 'pg_dump -U \"\$POSTGRES_USER\" -d \"\$POSTGRES_DB\" -Fc'"
fi
psql_run() { eval "$PSQL" '"$@"'; }

read -r -d '' COMPTAGES_SQL <<'SQL' || true
SELECT 'Comptes ' || role || CASE WHEN "id" ~ '^(fictif-|f1c71f00-0000-4000-8000-)' THEN ' (fictifs)' ELSE '' END, count(*)
  FROM "User" GROUP BY role, "id" ~ '^(fictif-|f1c71f00-0000-4000-8000-)' ORDER BY 1;
SELECT 'Recettes du mois' || CASE WHEN "id" ~ '^(fictif-|f1c71f00-0000-4000-8000-)' THEN ' (fictives)' ELSE ' (réelles)' END,
       count(*) || ' tickets, ' || COALESCE(sum("montant"), 0)::bigint || ' FCFA'
  FROM "Transaction" WHERE "statut" = 'PAYE' AND "date" >= date_trunc('month', current_date)
  GROUP BY "id" ~ '^(fictif-|f1c71f00-0000-4000-8000-)' ORDER BY 1;
SELECT 'Recettes du jour (toutes)', count(*) || ' tickets, ' || COALESCE(sum("montant"), 0)::bigint || ' FCFA'
  FROM "Transaction" WHERE "statut" = 'PAYE' AND "date" >= current_date;
SELECT 'Caisses à valider', count(*) FROM "CashClosure" WHERE "statut" = 'CLOTUREE';
SELECT 'Motos (dont en retard)', count(*) || ' (' || count(*) FILTER (WHERE "enRetard" OR "prochainPaiement" < now()) || ')'
  FROM "MotoRegistration";
SELECT 'État civil (en attente)', count(*) || ' (' || count(*) FILTER (WHERE "statut" = 'EN_ATTENTE') || ')' FROM "EtatCivilRequest";
SELECT 'Urbanisme (en attente)', count(*) || ' (' || count(*) FILTER (WHERE "statut" = 'EN_ATTENTE') || ')' FROM "UrbanismeCase";
SELECT 'Commissions (à valider)', count(*) || ' (' || count(*) FILTER (WHERE "statut" = 'ENREGISTREE') || ')' FROM "FishCommission";
SELECT 'Expéditions', count(*) FROM "ShippingExpedition";
SELECT 'Loyers du marché (impayés)', count(*) || ' (' || count(*) FILTER (WHERE "statut" <> 'PAYE') || ')' FROM "MarketPayment";
SELECT 'Demandes budgétaires (en attente)', count(*) || ' (' || count(*) FILTER (WHERE "statut" = 'EN_ATTENTE') || ')' FROM "BudgetRequest";
SELECT 'Lignes fictives', sum(n) FROM (
  SELECT count(*) AS n FROM "User" WHERE "id" ~ '^(fictif-|f1c71f00-0000-4000-8000-)' UNION ALL SELECT count(*) FROM "Contribuable" WHERE "id" ~ '^(fictif-|f1c71f00-0000-4000-8000-)'
  UNION ALL SELECT count(*) FROM "Transaction" WHERE "id" ~ '^(fictif-|f1c71f00-0000-4000-8000-)' UNION ALL SELECT count(*) FROM "CashClosure" WHERE "id" ~ '^(fictif-|f1c71f00-0000-4000-8000-)'
  UNION ALL SELECT count(*) FROM "MotoRegistration" WHERE "id" ~ '^(fictif-|f1c71f00-0000-4000-8000-)' UNION ALL SELECT count(*) FROM "MotoPayment" WHERE "id" ~ '^(fictif-|f1c71f00-0000-4000-8000-)'
  UNION ALL SELECT count(*) FROM "EtatCivilRequest" WHERE "id" ~ '^(fictif-|f1c71f00-0000-4000-8000-)' UNION ALL SELECT count(*) FROM "UrbanismeCase" WHERE "id" ~ '^(fictif-|f1c71f00-0000-4000-8000-)'
  UNION ALL SELECT count(*) FROM "Fisherman" WHERE "id" ~ '^(fictif-|f1c71f00-0000-4000-8000-)' UNION ALL SELECT count(*) FROM "FishingBoat" WHERE "id" ~ '^(fictif-|f1c71f00-0000-4000-8000-)'
  UNION ALL SELECT count(*) FROM "FishCommission" WHERE "id" ~ '^(fictif-|f1c71f00-0000-4000-8000-)' UNION ALL SELECT count(*) FROM "RefrigeratedTruck" WHERE "id" ~ '^(fictif-|f1c71f00-0000-4000-8000-)'
  UNION ALL SELECT count(*) FROM "ShippingExpedition" WHERE "id" ~ '^(fictif-|f1c71f00-0000-4000-8000-)' UNION ALL SELECT count(*) FROM "MarketPlace" WHERE "id" ~ '^(fictif-|f1c71f00-0000-4000-8000-)'
  UNION ALL SELECT count(*) FROM "MarketPayment" WHERE "id" ~ '^(fictif-|f1c71f00-0000-4000-8000-)' UNION ALL SELECT count(*) FROM "BudgetLine" WHERE "id" ~ '^(fictif-|f1c71f00-0000-4000-8000-)'
  UNION ALL SELECT count(*) FROM "BudgetRequest" WHERE "id" ~ '^(fictif-|f1c71f00-0000-4000-8000-)' UNION ALL SELECT count(*) FROM "AuditLog" WHERE "id" ~ '^(fictif-|f1c71f00-0000-4000-8000-)'
  UNION ALL SELECT count(*) FROM "Incident" WHERE "id" ~ '^(fictif-|f1c71f00-0000-4000-8000-)' UNION ALL SELECT count(*) FROM "AppNotification" WHERE "id" ~ '^(fictif-|f1c71f00-0000-4000-8000-)') t;
SQL
comptages() { printf '%s\n' "$COMPTAGES_SQL" | psql_run -At -F ' : '; }

sauvegarder() {
  local dossier=${BACKUP_DIR:-$APP_DIR/backups} fichier
  install -d -m 700 "$dossier"
  fichier="$dossier/avant_donnees_fictives_${MODE}_$(date -u +%Y%m%dT%H%M%SZ).dump"
  eval "$PG_DUMP" > "$fichier"
  [[ -s $fichier ]] || die "sauvegarde vide : rien n'a été modifié."
  chmod 600 "$fichier"
  printf 'Sauvegarde : %s\n' "$(basename "$fichier")"
}

printf '== Avant (%s)\n' "$MODE"
comptages

case $MODE in
  apercu)
    printf '\n== Essai complet annulé : état après insertion\n'
    { echo 'BEGIN;'; cat "$SQL_DIR/donnees-fictives-retirer.sql" "$SQL_DIR/donnees-fictives-inserer.sql"; printf '%s\n' "$COMPTAGES_SQL"; echo 'ROLLBACK;'; } \
      | psql_run -At -F ' : '
    printf '\nRien n'"'"'a été modifié (ROLLBACK).\n'
    ;;
  inserer)
    sauvegarder
    { echo 'BEGIN;'; cat "$SQL_DIR/donnees-fictives-retirer.sql" "$SQL_DIR/donnees-fictives-inserer.sql"; echo 'COMMIT;'; } | psql_run
    printf '\n== Après insertion\n'; comptages
    ;;
  retirer)
    sauvegarder
    { echo 'BEGIN;'; cat "$SQL_DIR/donnees-fictives-retirer.sql"; echo 'COMMIT;'; } | psql_run
    printf '\n== Après retrait\n'; comptages
    ;;
esac
