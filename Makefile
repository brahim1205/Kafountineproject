SHELL := /bin/bash

.PHONY: help check backend-check security-scan validate-prod-env validate-prod-template prod-preflight prod-smoke up-dev down-dev logs-dev reset-dev bootstrap-dev-db dev-local backend-local backend-local-no-db front-local

help:
	@echo "Modes disponibles:"
	@echo "  make backend-local     -> démarre PostgreSQL/Redis de dev, prépare la base, puis lance le backend"
	@echo "  make backend-local-no-db -> lance seulement le backend (DB déjà prête)"
	@echo "  make front-local       -> lance l'interface Angular en local"
	@echo "  make demo / demo-stop  -> lance / arrête une démonstration complète avec des données fictives"
	@echo "  make up-dev            -> démarre PostgreSQL et Redis de développement"
	@echo "  make validate-prod-env -> vérifie que .env.prod ne contient pas de placeholders"
	@echo "  make security-scan     -> vérifie secrets/fichiers runtime suivis par Git"
	@echo "  make validate-prod-template -> vérifie seulement la structure du template .env.prod"
	@echo "  make prod-preflight    -> lance les vérifications repo + build + tests avant prod"
	@echo "  make prod-smoke URL=https://domaine -> lance le smoke test HTTP post-déploiement"
	@echo "  make check            -> lance la vérification backend"

check:
	cd backend-spring && mvn -q -Dmaven.test.skip=true package

backend-check:
	cd backend-spring && mvn -q -Dmaven.test.skip=true package

security-scan:
	bash ./scripts/security-repo-scan.sh

validate-prod-env:
	bash ./scripts/validate-prod-env.sh .env.prod

validate-prod-template:
	bash ./scripts/validate-prod-env.sh --allow-placeholders .env.prod

prod-preflight:
	bash ./scripts/prod-preflight.sh .env.prod

prod-smoke:
	test -n "$(URL)" || (echo "Usage: make prod-smoke URL=https://your-domain.com" && exit 1)
	bash ./scripts/smoke-prod.sh "$(URL)"

# Le backend lit sa configuration dans l'environnement : on charge database/.env avant de le lancer.
LOAD_DEV_ENV = set -a && . ../database/.env && set +a

up-dev:
	docker compose -f docker-compose.dev.yml up -d --wait postgres redis

down-dev:
	docker compose -f docker-compose.dev.yml down --remove-orphans

logs-dev:
	docker compose -f docker-compose.dev.yml logs -f --tail=200

reset-dev:
	docker compose -f docker-compose.dev.yml down -v --remove-orphans
	docker compose -f docker-compose.dev.yml up -d --wait postgres redis

bootstrap-dev-db:
	cd database && test -f .env || cp .env.example .env
	cd database && npm ci
	cd database && npm run prisma:generate
	cd backend-spring && $(LOAD_DEV_ENV) && mvn -q -Dmaven.test.skip=true package && java -jar target/gestion-municipale-spring-1.0.0.jar migrer
	cd database && npm run prisma:seed

dev-local: up-dev bootstrap-dev-db
	cd backend-spring && $(LOAD_DEV_ENV) && mvn spring-boot:run

backend-local: up-dev bootstrap-dev-db
	cd backend-spring && $(LOAD_DEV_ENV) && mvn spring-boot:run

backend-local-no-db:
	cd database && test -f .env || cp .env.example .env
	cd backend-spring && $(LOAD_DEV_ENV) && mvn spring-boot:run

front-local:
	cd front-angular && (test -d node_modules || npm ci) && npm start

# Application complète avec des données fictives dans une base à part (jamais en production).
demo:
	bash ./scripts/demo-locale.sh start

demo-stop:
	bash ./scripts/demo-locale.sh stop

.PHONY: hooks demo demo-stop
hooks:
	git config core.hooksPath .githooks
