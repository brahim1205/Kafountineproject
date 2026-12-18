# Checklist Production

État au 28 novembre 2026. Une case cochée indique un point vérifié, avec la preuve entre parenthèses.
Une case vide reste à faire ou à confirmer par l'exploitant.

## Obligatoire avant déploiement

- [ ] Rotater tous les secrets déjà exposés localement ou dans un ancien dépôt (`POSTGRES_PASSWORD`, `JWT_*`, `REDIS_PASSWORD`, `GRAFANA_ADMIN_PASSWORD`, `DATABASE_URL`) — à confirmer par l'exploitant
- [x] Remplacer tous les placeholders de [`.env.prod`](./.env.prod) (le backend refuse de démarrer en production avec une configuration invalide ; il tourne)
- [x] Vérifier les secrets GitHub Actions: `SSH_HOST`, `SSH_USERNAME`, `SSH_KEY` (déploiements, sauvegardes et alertes réussis). Les images sont publiées sur GHCR avec `GITHUB_TOKEN` : `DOCKER_USERNAME`/`DOCKER_PASSWORD` ne servent plus
- [x] Vérifier le domaine, DNS et les certificats HTTPS du serveur (orbyteconsulting.tech en HTTPS, HSTS actif)
- [ ] Vérifier que `JWT_SECRET` et `JWT_REFRESH_SECRET` sont distincts et font au moins 32 caractères — contrôlé au démarrage par le backend, à confirmer lors de la rotation
- [x] Configurer `TRUST_PROXY` avec des proxys explicites (`loopback,linklocal,uniquelocal` ou CIDR/IP), jamais `true` ni un simple nombre (22/11 : le backend journalise les vraies IP clientes)
- [x] Garder `ENABLE_API_DOCS=false` en production (`/api/docs` répond 404)
- [x] Si `ENABLE_METRICS=true`, configurer `METRICS_BEARER_TOKEN` avec au moins 32 caractères et restreindre l’accès réseau à `/metrics` (`/metrics` n'est pas exposé publiquement)
- [ ] Exécuter `make validate-prod-env`
- [x] Exécuter `make security-scan` (scan des secrets TruffleHog et `security-repo-scan.sh` à chaque PR et déploiement)
- [ ] Exécuter `bash ./scripts/prod-preflight.sh .env.prod`
- [x] Vérifier le rendu Compose: `docker compose --env-file .env.prod -f docker-compose.prod.yml config` (22/11)
- [x] Vérifier que les migrations SQL (Flyway) sont versionnées et applicables (appliquées automatiquement à chaque déploiement, testées en CI)
- [x] Vérifier qu’aucun fichier runtime n’est suivi par Git (`pg_data/`, `*.db`, `*.db-journal`, `*.backup`, `.env` réel)
- [x] Vérifier l’accès SSH au serveur de production

## Obligatoire avant go-live

- [x] Déployer avec [`.github/workflows/deploy.yml`](./.github/workflows/deploy.yml) (dernier déploiement : PR #93)
- [x] Vérifier que les conteneurs sont sains : `ssh root@72.62.234.215 'cd /opt/kafontine && docker compose -f docker-compose.prod.yml ps'` (22/11)
- [x] Vérifier la disponibilité avec `bash ./scripts/smoke-prod.sh https://votre-domaine` (contrôle `/ready` à chaque déploiement)
- [x] Exécuter un backup réel via [`.github/workflows/backup.yml`](./.github/workflows/backup.yml) (quotidien, réussi)
- [x] Tester une restauration via [`.github/workflows/disaster-recovery.yml`](./.github/workflows/disaster-recovery.yml) (18/11, réussie)
- [ ] Tester un rollback via [`.github/workflows/rollback.yml`](./.github/workflows/rollback.yml) — jamais lancé
- [x] Vérifier les logs applicatifs (taille plafonnée, erreurs regroupées dans la page Incidents du super admin)
- [ ] Installer les alertes du serveur : workflow « Installer les alertes », puis vérifier la réception de l'e-mail de test
- [ ] Vider les données de démonstration et créer les vrais comptes (RUNBOOK_PRODUCTION.md, « Mise en service »)

## Optionnel mais recommandé

- [ ] Ajouter plus de tests métier backend et frontend
- [x] Documenter les responsabilités d’exploitation ([EXPLOITATION.md](./EXPLOITATION.md), à compléter avec les noms)
- [ ] Faire un test de charge basique (`scripts/test-charge.js`, jamais contre la production)
- [ ] Journaliser un incident simulé et sa résolution
