#!/usr/bin/env bash
set -euo pipefail
repo=$(cd "$(dirname "$0")/../.." && pwd)
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
mkdir -p "$tmp/bin" "$tmp/app"
cp "$repo/scripts/tests/docker-stub.sh" "$tmp/bin/docker"
chmod +x "$tmp/bin/docker"
ln -s /bin/true "$tmp/bin/sleep"
export PATH="$tmp/bin:$PATH"
export STUB_LOG="$tmp/docker.log"
touch "$tmp/app/.env.prod" "$tmp/app/docker-compose.prod.yml"

bash "$repo/scripts/backup-production.sh" "$tmp/app" kafontine_ok.dump
test -s "$tmp/app/backups/kafontine_ok.dump"
tar -tzf "$tmp/app/backups/kafontine_ok.uploads.tar.gz" | grep -q upload-1.jpg
test -e "$tmp/app/backups/mensuel/$(date -u +%Y-%m).dump"
test -e "$tmp/app/backups/annuel/$(date -u +%Y).uploads.tar.gz"
# Backend arrêté : la base est quand même sauvegardée, sans archive de photos.
STUB_FAIL=uploads bash "$repo/scripts/backup-production.sh" "$tmp/app" kafontine_sans_photos.dump
test -s "$tmp/app/backups/kafontine_sans_photos.dump"
test ! -e "$tmp/app/backups/kafontine_sans_photos.uploads.tar.gz"
# Une sauvegarde avant déploiement ne remplace pas les archives longue durée.
bash "$repo/scripts/backup-production.sh" "$tmp/app" pre_deploy_1.dump
test "$(find "$tmp/app/backups/mensuel" -name '*.dump' | wc -l)" -eq 1
for failure in dump archive; do
  if STUB_FAIL=$failure bash "$repo/scripts/backup-production.sh" "$tmp/app" "kafontine_$failure.dump"; then
    echo "Expected backup failure: $failure" >&2
    exit 1
  fi
  test ! -e "$tmp/app/backups/kafontine_$failure.dump"
done
if bash "$repo/scripts/backup-production.sh" "$tmp/app" ../escape.dump; then exit 1; fi
test -z "$(find "$tmp/app/backups" -name '.*.dump.*' -print)"
test -z "$(find "$tmp/app/backups" -name '.*.uploads.tar.gz.*' -print)"

for service in front frontend; do
  : > "$STUB_LOG"
  STUB_FRONT=$service bash "$repo/scripts/deploy-images.sh" "$tmp/app" registry/app-backend:abc registry/app-frontend:abc
  grep -q "pull backend $service" "$STUB_LOG"
  grep -q 'run --rm -T --no-deps backend migrer' "$STUB_LOG"
  grep -q "$service:" "$tmp/app/.compose-images.yml"
  if grep -q 'system prune\|otel-collector' "$STUB_LOG"; then exit 1; fi
done

: > "$STUB_LOG"
bash "$repo/scripts/deploy-images.sh" "$tmp/app" registry/app-backend:previous registry/app-frontend:previous rollback
if grep -q 'backend migrer' "$STUB_LOG"; then exit 1; fi
cp "$tmp/app/.compose-images.yml" "$tmp/last-success.yml"
# Migration en échec : le déploiement s'arrête avant de remplacer le backend en service.
: > "$STUB_LOG"
if STUB_FAIL=migration bash "$repo/scripts/deploy-images.sh" "$tmp/app" registry/app-backend:migration registry/app-frontend:migration; then exit 1; fi
if grep -q 'up -d --no-build' "$STUB_LOG"; then exit 1; fi
cmp "$tmp/last-success.yml" "$tmp/app/.compose-images.yml"
if STUB_FAIL=readiness bash "$repo/scripts/deploy-images.sh" "$tmp/app" registry/app-backend:broken registry/app-frontend:broken; then exit 1; fi
cmp "$tmp/last-success.yml" "$tmp/app/.compose-images.yml"
# Alertes du serveur : un e-mail seulement s'il y a quelque chose à signaler.
mkdir -p "$tmp/app/scripts"
cp "$repo/scripts/alertes-production.sh" "$repo/scripts/resume-erreurs.py" "$tmp/app/scripts/"
cat > "$tmp/app/scripts/envoyer-alerte.py" <<'PY'
import os, sys
with open(os.environ["STUB_MAILS"], "a", encoding="utf-8") as sortie:
    sortie.write(os.environ["ALERT_SUBJECT"] + "\n" + open(sys.argv[-1], encoding="utf-8").read())
PY
cat > "$tmp/bin/curl" <<'SH'
#!/usr/bin/env bash
[[ "${STUB_FAIL:-}" != site ]]
SH
chmod +x "$tmp/bin/curl"
export STUB_MAILS="$tmp/mails.txt"
if bash "$repo/scripts/alertes-production.sh" "$tmp/app"; then exit 1; fi # configuration absente
printf 'ALERT_EMAIL=a@example.test\nHEALTH_URL=https://example.test/ready\n' > "$tmp/app/.alertes.env"
: > "$STUB_MAILS"
bash "$repo/scripts/alertes-production.sh" "$tmp/app"
test ! -s "$STUB_MAILS"
test -s "$tmp/app/.alertes-derniere-execution"
STUB_LOGS='{"type":"error","path":"/api/v1/tickets","message":"panne"}' bash "$repo/scripts/alertes-production.sh" "$tmp/app"
grep -q 'Alerte production' "$STUB_MAILS"
grep -q 'panne' "$STUB_MAILS"
: > "$STUB_MAILS"
STUB_FAIL=site bash "$repo/scripts/alertes-production.sh" "$tmp/app"
grep -q 'Le site ne répond pas' "$STUB_MAILS"
: > "$STUB_MAILS"
STUB_FAIL=logs bash "$repo/scripts/alertes-production.sh" "$tmp/app"
grep -q 'Lecture des logs du backend impossible' "$STUB_MAILS"
: > "$STUB_MAILS"
bash "$repo/scripts/alertes-production.sh" "$tmp/app" test
grep -q 'Test des alertes' "$STUB_MAILS"
if bash "$repo/scripts/alertes-production.sh" "$tmp/app" inconnu; then exit 1; fi
# Doublons de téléphone : lecture seule, sortie en compteurs et identifiants.
printf 'SELECT 1;\n' > "$tmp/doublons.sql"
bash "$repo/scripts/doublons-telephone.sh" "$tmp/app" "$tmp/doublons.sql" > "$tmp/doublons.md"
grep -q 'Groupes de fiches au même téléphone : 1' "$tmp/doublons.md"
grep -q '| 1 | id-b | 2026-03-04 |' "$tmp/doublons.md"
if bash "$repo/scripts/doublons-telephone.sh" "$tmp/app" 2>/dev/null; then exit 1; fi # requête absente
printf 'PRODUCTION_SCRIPT_TESTS=ok\n'
