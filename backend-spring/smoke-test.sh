#!/usr/bin/env bash
# Parcours rapide sur un serveur de développement : crée ses propres données, puis les retire.
# Un contribuable qui a un ticket, même annulé, ne se supprime pas : sa fiche est désactivée.
# À ne pas lancer en production.
set -euo pipefail

BASE_URL="${BASE_URL:-http://127.0.0.1:3000}"
ORIGIN="${SMOKE_ORIGIN:-http://127.0.0.1:5174}"
EMAIL="${SMOKE_EMAIL:-superadmin@kafountine.gouv.sn}"
PASSWORD="${SMOKE_PASSWORD:?Définir SMOKE_PASSWORD}"
JAR="$(mktemp)"
trap 'rm -f "$JAR"' EXIT
API="$BASE_URL/api/v1"
STAMP="$(date +%s)"

field() { python3 -c 'import json, sys
valeur = json.load(sys.stdin)
for cle in sys.argv[1].split("."): valeur = valeur[cle]
print(valeur)' "$1"; }
call() { # méthode chemin [corps]
  curl -fsS -b "$JAR" -c "$JAR" -X "$1" "$API$2" -H "Origin: $ORIGIN" -H 'Content-Type: application/json' ${3:+-d "$3"}
}

curl -fsS "$BASE_URL/ready" >/dev/null
call POST /auth/login "{\"email\":\"$EMAIL\",\"password\":\"$PASSWORD\"}" >/dev/null
call GET /auth/me >/dev/null
call GET /transactions/categories >/dev/null

FORMATION="$(call POST /formations '{"nom":"SMOKE","domaine":"Test","duree":"1 jour","responsable":"Smoke","budget":1,"dateDebut":"2026-10-06","dateFin":"2026-10-07"}' | field data.id)"
call DELETE "/formations/$FORMATION" >/dev/null

USER_ID="$(call POST /users "{\"email\":\"smoke-$STAMP@example.local\",\"password\":\"Smoke-Passe-$STAMP!\",\"nom\":\"Smoke\",\"prenom\":\"Spring\",\"role\":\"AGENT\"}" | field data.id)"
call DELETE "/users/$USER_ID" >/dev/null

NIN="SMOKE-$STAMP"; PHONE="+22177$STAMP"
CONTRIBUABLE="$(call POST /contribuables "{\"nin\":\"$NIN\",\"nom\":\"Smoke\",\"prenom\":\"Test\",\"dateNaiss\":\"1990-01-01\",\"lieuNaiss\":\"Kafountine\",\"adresse\":\"Test\",\"telephone\":\"$PHONE\"}" | field data.id)"
TICKET="$(call POST /transactions "{\"contribuableId\":\"$CONTRIBUABLE\",\"type\":\"test\",\"service\":\"Smoke\",\"montant\":25,\"statut\":\"EN_ATTENTE\"}" | field data.id)"

call DELETE "/transactions/$TICKET" >/dev/null
ACTIF="$(call PUT "/contribuables/$CONTRIBUABLE" '{"isActive":false}' | field data.isActive)"
[ "$ACTIF" = "false" ] || { echo "La fiche du contribuable n'a pas été désactivée." >&2; exit 1; }
echo "SPRING_SMOKE=ok"
