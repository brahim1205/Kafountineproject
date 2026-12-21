#!/usr/bin/env bash
# Pare-feu du serveur de production (ufw), lancé par le workflow .github/workflows/pare-feu.yml.
#   diagnostic : affiche l'état sans rien modifier (ports écoutés, ports publiés par Docker, ufw, SSH).
#   appliquer  : n'autorise en entrée que SSH, HTTP et HTTPS. Arme d'abord un minuteur de secours qui
#                désactive ufw dans 10 minutes : si la connexion SSH est perdue, l'accès revient seul.
#   confirmer  : annule le minuteur de secours, une fois une nouvelle connexion SSH réussie.
#   retirer    : désactive ufw (retour à l'état d'avant).
# Limite connue : Docker écrit ses propres règles iptables, ufw ne filtre donc pas les ports publiés par
# un conteneur (section « ports: » du compose). Le diagnostic les liste ; ils doivent rester sur 127.0.0.1.
set -euo pipefail

MODE="${1:-diagnostic}"
SECOURS=kafontine-parefeu-secours

if [ "$(id -u)" -eq 0 ]; then S=; elif sudo -n true 2>/dev/null; then S="sudo -n"; else
  echo "root ou sudo sans mot de passe requis" >&2; exit 1
fi

ports_ssh() {
  # Port(s) réellement configurés pour sshd ; 22 par défaut.
  local ports
  ports="$($S sshd -T 2>/dev/null | awk '$1 == "port" {print $2}' | sort -u || true)"
  printf '%s\n' "${ports:-22}"
}

case "$MODE" in
  diagnostic)
    echo "== Ports en écoute (hors boucle locale)"
    $S ss -Htlnp | awk '{print $4, $6}' | grep -vE '^(127\.|\[::1\]|::1)' || true
    echo "== Ports publiés par Docker"
    docker ps --format '{{.Names}} {{.Ports}}' 2>/dev/null || $S docker ps --format '{{.Names}} {{.Ports}}' || true
    echo "== ufw"
    if command -v ufw >/dev/null; then $S ufw status verbose; else echo "ufw non installé"; fi
    echo "== SSH"
    echo "ports : $(ports_ssh | tr '\n' ' ')"
    $S sshd -T 2>/dev/null | grep -E '^(passwordauthentication|permitrootlogin|pubkeyauthentication) ' || true
    echo "fail2ban : $(systemctl is-active fail2ban 2>/dev/null || true)"
    ;;
  appliquer)
    if ! command -v ufw >/dev/null; then
      $S apt-get update -qq && DEBIAN_FRONTEND=noninteractive $S apt-get install -y -qq ufw
    fi
    # Minuteur de secours armé AVANT toute règle.
    $S systemctl stop "$SECOURS.timer" 2>/dev/null || true
    $S systemctl reset-failed "$SECOURS.service" "$SECOURS.timer" 2>/dev/null || true
    $S systemd-run --quiet --unit "$SECOURS" --on-active=10min "$(command -v ufw)" disable
    echo "Minuteur de secours armé : ufw sera désactivé dans 10 minutes sans confirmation."
    $S ufw default deny incoming
    $S ufw default allow outgoing
    for port in $(ports_ssh); do $S ufw allow "$port/tcp" comment 'SSH'; done
    $S ufw allow 80/tcp comment 'HTTP'
    $S ufw allow 443/tcp comment 'HTTPS'
    $S ufw --force enable
    $S ufw status verbose
    ;;
  confirmer)
    $S systemctl stop "$SECOURS.timer" 2>/dev/null || true
    $S systemctl reset-failed "$SECOURS.service" "$SECOURS.timer" 2>/dev/null || true
    echo "Minuteur de secours annulé : le pare-feu reste actif."
    $S ufw status
    ;;
  retirer)
    $S ufw disable
    $S systemctl stop "$SECOURS.timer" 2>/dev/null || true
    ;;
  *)
    echo "Mode inconnu : $MODE (diagnostic, appliquer, confirmer, retirer)" >&2
    exit 2
    ;;
esac
