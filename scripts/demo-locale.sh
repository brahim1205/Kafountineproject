#!/usr/bin/env bash
# Application complète avec des données fictives, sur cet ordinateur seulement.
#   demo-locale.sh start  prépare la base « kafountine_demo », puis lance l'API et l'interface
#   demo-locale.sh stop   arrête tout (les données fictives sont recréées au prochain démarrage)
# PostgreSQL et Redis de démonstration ont leurs propres ports et dossier : la base de développement n'est pas touchée.
set -euo pipefail
repo=$(cd "$(dirname "$0")/.." && pwd)
dossier="$repo/.demo"
port_pg=55440 port_redis=56440 port_api=3000 port_web=4200
pgbin=$(dirname "$(command -v initdb || ls -d /usr/lib/postgresql/*/bin/initdb | sort -V | tail -1)")

arreter() {
  local nom pid
  for nom in web api; do
    pid=$(cat "$dossier/$nom.pid" 2>/dev/null || true)
    # Seulement le programme lancé ici : un numéro de processus peut avoir été réattribué.
    if [[ "$pid" =~ ^[0-9]+$ && "$(readlink "/proc/$pid/cwd" 2>/dev/null)" == "$repo"/* ]]; then kill -- "-$pid" 2>/dev/null || true; fi
  done
  redis-cli -p $port_redis shutdown nosave >/dev/null 2>&1 || true
  if [[ -f "$dossier/pg/postmaster.pid" ]]; then "$pgbin/pg_ctl" -D "$dossier/pg" -m fast -w stop >/dev/null || true; fi
}
occupe() { (exec 3<>"/dev/tcp/127.0.0.1/$1") 2>/dev/null; }
attendre() { # nom, url
  for _ in {1..90}; do
    if curl -sf -o /dev/null "$2"; then return 0; fi
    sleep 1
  done
  echo "Pas de réponse. Journal : $dossier/$1.log" >&2
  return 1
}

case "${1:-}" in
  stop) arreter; echo 'Démonstration arrêtée.'; exit 0 ;;
  start) ;;
  *) echo 'Usage : demo-locale.sh start|stop' >&2; exit 2 ;;
esac

# Outils : Java 17 et Maven sont cherchés aux emplacements habituels s'ils ne sont pas dans le PATH.
if [[ -z "${JAVA_HOME:-}" ]]; then
  for j in /usr/lib/jvm/java-17-openjdk-* /usr/lib/jvm/temurin-17-*; do if [[ -x "$j/bin/javac" ]]; then export JAVA_HOME=$j; break; fi; done
fi
if [[ -n "${JAVA_HOME:-}" ]]; then PATH="$JAVA_HOME/bin:$PATH"; fi
if ! command -v mvn >/dev/null; then
  for m in "$HOME"/.m2/wrapper/dists/apache-maven-*/*/bin; do if [[ -x "$m/mvn" ]]; then PATH="$m:$PATH"; fi; done
fi
for outil in java mvn node npm redis-server redis-cli openssl curl; do
  command -v "$outil" >/dev/null || { echo "Il manque « $outil » pour lancer la démonstration." >&2; exit 1; }
done

arreter
for p in $port_pg $port_redis $port_api $port_web; do
  for _ in {1..20}; do occupe "$p" || break; sleep 1; done
  if occupe "$p"; then echo "Le port $p est déjà utilisé : arrêtez le programme qui l'occupe, puis relancez." >&2; exit 1; fi
done
mkdir -p "$dossier"
# Clés tirées au hasard à chaque lancement ; la base locale n'a pas de mot de passe et n'écoute que sur cet ordinateur.
cle_acces=$(openssl rand -hex 32)
cle_session=$(openssl rand -hex 32)
base_demo="postgresql://postgres@127.0.0.1:$port_pg/kafountine_demo?schema=public"
export JWT_SECRET=${cle_acces}
export JWT_REFRESH_SECRET=${cle_session}
export DATABASE_URL=${base_demo}
export NODE_ENV=development PORT=$port_api REDIS_URL="redis://127.0.0.1:$port_redis"
export CORS_ORIGIN="http://localhost:$port_web,http://127.0.0.1:$port_web" SEED_DEFAULT_PASSWORD="${DEMO_PASSWORD:-Demo-Kafountine-2026}"

echo '1/4 Base de données de démonstration…'
[[ -d "$dossier/pg" ]] || "$pgbin/initdb" -D "$dossier/pg" -U postgres --auth=trust -E UTF8 >/dev/null
"$pgbin/pg_ctl" -D "$dossier/pg" -o "-p $port_pg -k /tmp -c listen_addresses=127.0.0.1" -l "$dossier/pg.log" -w start >/dev/null
redis-server --port $port_redis --bind 127.0.0.1 --save '' --appendonly no --daemonize yes --dir "$dossier" >/dev/null
# Base repartie de zéro à chaque démarrage : elle ne contient que des données fictives.
"$pgbin/dropdb" -h 127.0.0.1 -p $port_pg -U postgres --if-exists --force kafountine_demo 2>/dev/null
"$pgbin/createdb" -h 127.0.0.1 -p $port_pg -U postgres kafountine_demo

echo '2/4 Construction du backend…'
(cd "$repo/backend-spring" && mvn -q -Dmaven.test.skip=true package)
jar="$repo/backend-spring/target/gestion-municipale-spring-1.0.0.jar"
java -jar "$jar" migrer >"$dossier/migrer.log" 2>&1

echo '3/4 Données fictives…'
(
  cd "$repo/database"
  [[ -d node_modules ]] || npm ci --silent
  npx prisma generate >/dev/null
  npm run -s prisma:seed >"$dossier/seed.log" 2>&1 || { tail -n 20 "$dossier/seed.log" >&2; exit 1; }
  npm run -s demo
)

echo '4/4 Démarrage…'
(cd "$repo/backend-spring" && exec setsid java -jar "$jar" >"$dossier/api.log" 2>&1) &
echo $! >"$dossier/api.pid"
attendre api "http://127.0.0.1:$port_api/ready"
[[ -d "$repo/front-angular/node_modules" ]] || (cd "$repo/front-angular" && npm ci --silent)
(cd "$repo/front-angular" && PORT=$port_web exec setsid npx ng serve --host 127.0.0.1 --port $port_web >"$dossier/web.log" 2>&1) &
echo $! >"$dossier/web.pid"
attendre web "http://127.0.0.1:$port_web"

cat <<MSG

Démonstration prête : http://127.0.0.1:$port_web
Mot de passe de tous les comptes : $SEED_DEFAULT_PASSWORD
  superadmin@kafountine.gouv.sn   super administrateur
  admin@kafountine.gouv.sn        administrateur (consultation)
  regisseur@kafountine.gouv.sn    régisseur
  agent@kafountine.gouv.sn        agent de terrain
  finances@kafountine.gouv.sn     service des finances
  quaipeche@kafountine.gouv.sn    quai de pêche
  etatcivil@kafountine.gouv.sn    état civil
Arrêter : make demo-stop
MSG
