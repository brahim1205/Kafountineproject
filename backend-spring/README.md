# Backend Spring Boot - Kafountine Gestion municipale

Backend en production. Il expose l'API de l'application, sur la base PostgreSQL et Redis.
Le schéma est tenu par les migrations Flyway de `src/main/resources/db/migration` : `java -jar app.jar migrer` les applique
(déploiement, CI), et Spring Boot au démarrage.

Stack : Java 17, Spring Boot 3.5, JDBC (`NamedParameterJdbcTemplate`), Spring Data JPA (contribuables), Flyway, Redis, Nimbus JOSE pour les jetons JWT.
Configuration : variables d'environnement (`DATABASE_URL`, `REDIS_URL`, `JWT_SECRET`, `JWT_REFRESH_SECRET`, `CORS_ORIGIN`, etc.).
Port par défaut : `3000` (`PORT`).

## Construire et lancer

```bash
mvn -Dmaven.test.skip=true package
java -jar target/gestion-municipale-spring-1.0.0.jar
```

L'image de production se construit avec `Dockerfile.prod`.

## Vérifier

- `smoke-test.sh` : parcours rapide sur un serveur de développement (`SMOKE_PASSWORD` requis, jamais en production).
- Les tests d'intégration de `database/test` s’exécutent contre un serveur lancé grâce à `API_BASE_URL`.

## Faire évoluer l'API

Toute évolution d'une route, d'une validation ou d'une règle métier doit être faite dans `backend-spring`. Tant que `backend/` sert de référence,
