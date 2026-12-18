#!/usr/bin/env bash
# Recherche, en lecture seule, des contribuables qui partagent un téléphone (avant la contrainte d'unicité).
# Lancé sur le serveur par le workflow « Doublons téléphone » : bash -s -- <dossier> <requête.sql> < ce script.
# Sortie en Markdown : compteurs et identifiants seulement, ni nom ni numéro (les journaux du dépôt sont publics).
set -euo pipefail

app_dir=${1:-/opt/kafontine}
sql_file=${2:?Chemin de la requête SQL attendu}
test -s "$sql_file"
cd "$app_dir"
test -f .env.prod
test -f docker-compose.prod.yml
compose=(docker compose --env-file .env.prod -f docker-compose.prod.yml)

resultat=$("${compose[@]}" exec -T postgres \
  sh -ec 'exec psql -X -q -v ON_ERROR_STOP=1 -At -F "|" -U "$POSTGRES_USER" -d "$POSTGRES_DB"' < "$sql_file")

IFS='|' read -r _ fiches sans_chiffre groupes en_trop < <(grep '^RESUME|' <<<"$resultat")
echo "## Téléphones en double (lecture seule)"
echo
echo "- Contribuables : $fiches"
echo "- Groupes de fiches au même téléphone : $groupes"
echo "- Fiches en trop (à fusionner ou corriger) : $en_trop"
echo "- Fiches dont le téléphone ne contient aucun chiffre : $sans_chiffre"
if (( groupes > 0 )); then
  echo
  echo "| Groupe | Fiche | Créée le | Active | Transactions | État civil | Urbanisme | Places | Motos |"
  echo "|---|---|---|---|---|---|---|---|---|"
  grep '^FICHE|' <<<"$resultat" | while IFS='|' read -r _ groupe id cree active tr ec ur pl mo; do
    echo "| $groupe | $id | $cree | $active | $tr | $ec | $ur | $pl | $mo |"
  done
fi
