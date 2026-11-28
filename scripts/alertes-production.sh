#!/usr/bin/env bash
# Surveillance horaire lancée par le minuteur systemd du serveur (infra/systemd/kafontine-alertes.timer),
# indépendante de GitHub, dont les tâches planifiées peuvent prendre plusieurs heures de retard.
#   alertes-production.sh <dossier de l'application> [surveiller|test]
# Le site répond-il, le backend a-t-il journalisé des erreurs sur la dernière heure ? Si oui, un
# e-mail est envoyé avec la configuration <dossier>/.alertes.env (écrite par « Installer les alertes »).
# En mode test, un e-mail est toujours envoyé. Après un passage réussi, la date est écrite dans
# <dossier>/.alertes-derniere-execution : le workflow GitHub vérifie ainsi que le minuteur tourne.
set -uo pipefail
umask 077

app_dir=${1:?Dossier de l application requis}
mode=${2:-surveiller}
[[ "$mode" == surveiller || "$mode" == test ]] || { echo "Mode inconnu : $mode" >&2; exit 2; }
cd "$app_dir" || exit 1
config="$app_dir/.alertes.env"
[[ -r "$config" ]] || { echo "Configuration $config absente : lancer le workflow « Installer les alertes »." >&2; exit 1; }
health_url=$(sed -n 's/^HEALTH_URL=//p' "$config" | tail -1)
health_url=${health_url:-https://orbyteconsulting.tech/ready}

alerte=$(mktemp)
logs=$(mktemp)
trap 'rm -f "$alerte" "$logs"' EXIT

if [[ "$mode" == test ]]; then
  sujet="[Kafountine] Test des alertes"
  printf 'E-mail de test envoyé par le serveur le %s.\nSi vous le recevez, les alertes de production fonctionnent.\n' "$(date -u '+%F %T UTC')" > "$alerte"
else
  sujet="[Kafountine] Alerte production"
  if ! curl -fsS --max-time 20 --retry 2 --retry-delay 10 "$health_url" > /dev/null 2>&1; then
    printf 'Le site ne répond pas : %s\nVérifier le serveur (RUNBOOK_PRODUCTION.md).\n\n' "$health_url" >> "$alerte"
  fi
  if docker compose --env-file .env.prod -f docker-compose.prod.yml logs --no-log-prefix --since 61m backend > "$logs" 2>/dev/null; then
    python3 "$app_dir/scripts/resume-erreurs.py" < "$logs" >> "$alerte"
  else
    printf 'Lecture des logs du backend impossible.\n' >> "$alerte"
  fi
  if [[ -s "$alerte" ]]; then
    printf '\nDétail complet : étape 5 de RUNBOOK_PRODUCTION.md.\n' >> "$alerte"
  fi
fi

if [[ -s "$alerte" ]]; then
  if ! ALERT_SUBJECT="$sujet" python3 "$app_dir/scripts/envoyer-alerte.py" --config "$config" "$alerte"; then
    echo "E-mail d'alerte non envoyé" >&2
    exit 1
  fi
  echo "E-mail envoyé : $sujet"
else
  echo "Aucune erreur sur la dernière heure."
fi
date -u +%s > "$app_dir/.alertes-derniere-execution"
