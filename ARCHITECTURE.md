# Architecture

## Production

Un seul serveur exécute la pile décrite par `docker-compose.prod.yml`.

```text
Navigateur → HTTPS → frontend (Nginx + Angular) → backend (Spring Boot) → PostgreSQL
                                                                       → Redis
```

| Service | Rôle | Source |
|---|---|---|
| `frontend` | Sert l'interface et relaie `/api` vers le backend | `front-angular/` |
| `backend` | API REST, authentification par JWT en cookies ; applique les migrations Flyway (`migrer`) | `backend-spring/` |
| `postgres` | Données | image PostgreSQL |
| `redis` | Sessions et limites de débit | image Redis |

## Couches du backend

Chaque module de `backend-spring/src/main/java/.../modules/` suit le même découpage :

| Couche | Rôle | Exemple |
|---|---|---|
| `*Controller` | Route HTTP, droits (`@Roles`), validation des entrées | `TransactionsController` |
| DTO de requête | Corps reçu, avec ses contraintes Bean Validation (`@NotBlank`, `@Size`…) | `ContribuableCreation` |
| `*Service` | Règles métier : tarifs officiels, caisse ouverte, séparation des tâches, audit | `TransactionService` |
| `*Repository` | Interface : ce que le service demande à la base (méthodes et objets lus) | `TransactionRepository` |
| `Jdbc*Repository` | Implémentation : tout le SQL du module, et rien d'autre (`Jpa*Repository` pour les contribuables) | `JdbcTransactionRepository` |
| `*Vues` | Forme des réponses JSON : DTO typés (`record`) et leur construction | `TransactionVues` |

- Le schéma appartient à Prisma (`database/prisma`), qui le crée et le migre. Le SQL est écrit à la
  main (Spring JDBC, paramètres nommés) dans tous les modules sauf `contribuables`, qui passe par
  JPA / Hibernate. Aucune requête ne se trouve dans un contrôleur ni dans un service.
- **JPA dans le module contribuables** :
  - `ContribuableEntite` est l'entité de la table "Contribuable". Elle ne sort pas du dépôt : le service
    reçoit toujours le record `Contribuable`.
  - `ContribuablesJpa` est une interface Spring Data : `findByNin` est déduit de son nom, la recherche passe
    par une `Specification`, et la forme comparable du téléphone par une requête native, car JPQL ne sait
    pas écrire cette expression PostgreSQL.
  - `JpaContribuableRepository` implémente la même interface `ContribuableRepository` que
    `JdbcContribuableRepository`, gardé pour comparer les deux approches.
  - La propriété `kafountine.persistance.contribuables` choisit l'implémentation : `jpa` par défaut, `jdbc`
    pour revenir à Spring JDBC sans changer de code (variable `KAFOUNTINE_PERSISTANCE_CONTRIBUABLES=jdbc`).
  - Hibernate ne touche pas au schéma (`ddl-auto: none`).
  - Un seul `JpaTransactionManager` sert JPA et JDBC : une même transaction peut mêler les deux, avec un
    seul COMMIT.
  - Les écritures JPA sont envoyées tout de suite (`saveAndFlush`, `flush`) : un doublon refusé par la base
    lève alors son erreur dans le service, qui la traduit en 409, et non au COMMIT, où elle donnerait un 500.
  - Les deux versions ont été comparées réponse par réponse avec `scripts/comparer-reponses-api.mjs` et
    `scripts/comparer-ecritures-api.mjs`.
- **Migrations par Flyway** (`shared/config/MigrationsBase`) : fichiers SQL écrits à la main dans
  `backend-spring/src/main/resources/db/migration`, nommés `V<horodatage>__<description>.sql`. Chacun est
  appliqué une seule fois, dans l'ordre, et noté dans `flyway_schema_history` (version, somme de contrôle) :
  un fichier déjà appliqué ne se modifie plus, on en écrit un nouveau.
  - Au déploiement, `java -jar app.jar migrer` applique les migrations sans démarrer le serveur, avant de
    remplacer le backend en service : un échec arrête la mise en ligne. Spring Boot les applique aussi au
    démarrage, avant JPA (rien à faire si la commande est déjà passée).
  - Reprise de Prisma Migrate : les migrations jusqu'à `20261218010000` ont été appliquées en production par
    Prisma (table `_prisma_migrations`, conservée). À la première exécution, Flyway compare les deux
    historiques ; s'ils concordent exactement, il pose sa ligne de départ (baseline) à cette version sans rien
    rejouer, sinon il s'arrête sans toucher la base.
  - Prisma ne sert plus qu'au client des données de démonstration (`database/prisma/seed.ts`) et des tests
    d'API : `schema.prisma` est mis à jour avec chaque migration.
- Une règle d'unicité est vérifiée deux fois : par le service, qui donne un message clair (409), puis par
  la base, qui tranche quand deux enregistrements simultanés passent tous deux ce contrôle. Exemple : le
  téléphone d'un contribuable, unique sous sa forme comparable (index sur expression
  `Contribuable_telephone_cle_key`, écrit à la main dans sa migration). Le service traduit alors la
  violation de l'index (`DuplicateKeyException`) en ce même 409.
- Les services dépendent d'interfaces, jamais d'une implémentation `Jdbc*`. Il en va de même
  entre modules : un module n'appelle un autre module que par un port étroit, réduit aux méthodes
  dont il a besoin.

| Port | Utilisé par | Implémenté par |
|---|---|---|
| `CaisseOuverte` | recettes (taxes, marché, motos, état civil, urbanisme) | `CaisseService` |
| `EnregistrementTicket` | taxe de passage du quai de pêche | `TransactionService` |
| `SuiviImpayes` | tableau de bord | `RecouvrementService` |
| `TaxePassageRepository` | taxe de passage du quai de pêche | `JdbcQuaiPecheRepository` |
| `RevocationSessions` | gestion des utilisateurs | `SessionStore` |
| `SessionsRevoquees` (`shared`) | contrôle d'accès | `SessionStore` |
| `JournalIncidents` (`shared`) | gestion des erreurs | `IncidentService` |
| `AuditTrail` (`shared`) | tous les services | `JournalAuditTrail` |
| `JwtTokenService`, `Kv` (`shared`) | authentification, limites de débit | `JwtHs256`, `KvRedisOuMemoire` |

- `shared/` ne dépend d'aucun module : ce qu'il demande à un module passe par un port déclaré
  dans `shared/`.
- Ces règles sont vérifiées par `DependancesModulesTest`. Le test échoue si `shared/` importe un
  module, si un module importe la classe `Jdbc*` ou le contrôleur d'un autre module, ou si les
  modules forment un cycle. Le graphe des modules est enregistré dans
  `src/test/resources/architecture/dependances-modules.txt`. Un nouveau lien entre deux modules
  modifie ce fichier et apparaît donc dans le diff de la PR. Pour régénérer le fichier après relecture :
  `mvn test -Dtest=DependancesModulesTest -Darchitecture.ecrire=true`.
- Les règles communes sont écrites une seule fois : texte (`Texte`), fragments SQL (`Sql`),
  lecture d'une ligne (`Db`), formats de dates et de nombres attendus par le front (`Formats`), validation des entrées.
- Validation des entrées :
  - **Corps de requête : Bean Validation**, dans tous les modules. Le contrôleur reçoit `@Body @Valid UnDto dto`. Le DTO est un
    `record` qui porte ses contraintes : standard (`@NotBlank`, `@Size`, `@Pattern`) ou propres au projet
    (`@NumeroTelephone`, `@PieceIdentite`, `@Montant`, `@Identifiant`, `@Annee`, `@ModePaiement`, `@ValeurParmi`, `@DateLisible`,
    dans `shared/validation`). Une règle qui porte sur deux champs est une contrainte de classe, posée sur le record
    (`@AuMoinsUn` : « numeroPlace » ou « numero » pour une place de marché). Une liste d'objets se valide ligne par ligne avec `List<@Valid Ligne>`.
    Quand un même DTO sert à créer et à modifier, les groupes `Groupes.Creation` et `Groupes.Modification` séparent
    les règles : `@Body @Validated({Default.class, Groupes.Creation.class})` (exemple : `QuaiPecheEntrees`). `LiaisonCorps` convertit le
    JSON en DTO : clés inconnues et mauvais types refusés. Les erreurs sont rendues par `ErrorHandling`.
    Un DTO ne distingue pas une clé absente d'une clé à `null` ; quand `null` veut dire « effacer » (description d'une
    ligne budgétaire, occupant d'une place), le contrôleur le lit dans le corps brut avec `CorpsBrut.nul`.
    Exception voulue, la connexion : elle compte d'abord la tentative (limites anti force brute), puis valide le corps
    elle-même avec `LectureCorps` (mêmes règles, même format d'erreur). Avec `@Valid`, un corps invalide serait refusé
    avant d'être compté.
    Les tests passent par la vraie chaîne Spring MVC grâce à `ChaineMvc` (exemple : `UtilisateursValidationTest`).
  - **Paramètres d'URL et de requête** (`?year=`, `{id}`) : `Input`, avec un fichier par type de champ (`Str`, `Num`).
  - Dans les deux cas, la réponse est identique : 400 « Données invalides », avec `details` = `[{ field, message }]`.
  - `@RequestBody` n'est pas utilisé : le corps est déjà lu par le filtre `BodyParsing`, avant l'authentification.
- Les repositories renvoient des objets typés (`record`) : une ligne lue en base devient un
  objet métier dans sa méthode `depuis(row)`, seul endroit où une ligne `Map` est lue. Les `Map`
  restantes sont voulues : colonnes d'une mise à jour partielle, enveloppe des réponses
  (`Api`), claims JWT, contenu générique d'une sauvegarde.
- Les services renvoient des DTO typés : la forme de chaque réponse est écrite dans le code.

## Contrôle d'accès

Le contrôle d'accès passe par Spring Security (`shared/security/SecuriteConfig`), sans état ni session HTTP :
une chaîne de filtres qui s'exécute après les filtres de l'application (`spring.security.filter.order: 7`, donc
après la lecture du corps, le contrôle d'origine CSRF et la limite globale) et avant le contrôleur.

- **Authentification** : `AuthentificationJeton` lit le jeton d'accès (en-tête `Bearer` ou cookie), le vérifie,
  refuse une session révoquée et place l'utilisateur dans le `SecurityContext` (`JetonAuthentifie`, autorité
  `ROLE_<rôle>`) et dans la requête (`RequestContext.user`, lu par les contrôleurs). Il ne refuse rien lui-même :
  il note la raison (« Token requis », « Session expirée », « Token invalide »…).
- **Fermé par défaut** : `AccesParRoute` (un `AuthorizationManager`) retrouve la méthode du contrôleur qui servira
  la requête et lit ses annotations. Une route de l'application exige une session valide, sauf celles marquées
  `@Public` (connexion, rafraîchissement, mot de passe oublié, vérification d'un reçu, santé, documentation,
  métriques). `@Roles` restreint ensuite aux rôles listés ; l'administrateur (`ADMIN`) reste en consultation seule.
  Les règles restent à côté du code de chaque route, au lieu d'une liste d'URL à tenir à jour dans la configuration.
- **Refus** : `ReponsesRefus` répond 401 (non authentifié) ou 403 (droits insuffisants) au format d'erreur de l'API.
- Désactivé dans Spring Security car déjà assuré ailleurs : le jeton CSRF (voir `CsrfOrigine`), les en-têtes de
  sécurité (filtre `securityHeaders`), le formulaire de connexion et la session HTTP. `@RateLimit` reste appliqué
  par `LimitesInterceptor`, juste avant le contrôleur.
- **Jetons** : `JwtHs256` signe et vérifie avec Nimbus JOSE (bibliothèque de Spring Security) : HS256
  seulement, clés d'au moins 32 octets, `exp` et type vérifiés ; une session révoquée est refusée
  (`SessionsRevoquees`).
- **CSRF** : `CsrfOrigine` refuse une écriture portée par un cookie de session si son origine n'est pas
  dans `CORS_ORIGIN`.
- **Matrice des accès** : `src/test/resources/securite/routes-acces.txt` liste chaque route et ses rôles.
  `RoutesAccesTest` échoue si une route ne déclare pas son accès ou si la matrice change : toute
  ouverture de droits apparaît dans le diff de ce fichier et se relit avant fusion. Mise à jour :
  `mvn test -Dtest=RoutesAccesTest -Dsecurite.ecrire=true`.
- **Erreurs** : réponse `{ success: false, message, requestId }`. Une erreur du client reçoit son code
  (400 saisie ou JSON invalide, 401, 403, 404, 405, 409, 413 trop volumineux, 415, 429) et un message clair ;
  une erreur inattendue reçoit 500 et un message générique, sans détail interne, et laisse une trace
  (journal et incident) retrouvable par le `requestId`.
- **Limites de débit** (fenêtre fixe, compteurs dans Redis, 429 avec `Retry-After`) : globale sur `/api`
  (`API_RATE_LIMIT_MAX` par minute, par utilisateur sinon par IP) ; connexion par IP, par IP et compte,
  et par compte seul (4 × `LOGIN_RATE_LIMIT_MAX`) ; rafraîchissement, mot de passe oublié ou changé ;
  vérification publique d'un reçu ; PDF et exports ; sauvegarde et restauration.

## Couches du front

| Élément | Rôle |
|---|---|
| `core/api/api.service.ts` | Seul accès HTTP : ouvre l'enveloppe `{ success, data, meta }`, convertit les erreurs, ajoute la clé d'idempotence (`idempotent: true`) |
| `core/api/collection-api.ts` | CRUD d'une collection REST (liste paginée, création idempotente, modification, suppression) |
| `services/*.ts` | Un service par domaine, construit sur `ApiService` ; le corps des requêtes est passé en objet, jamais sérialisé à la main |
| `shared/utils/` | Formats (montants, dates), paramètres de liste, validation des formulaires |
  Un champ facultatif porte `@JsonInclude(NON_NULL)`. Les règles de calcul sans dépendance
  (`MotoReglement`) sont isolées pour être testées seules.
- Un service se teste sans base en simulant son repository et ses ports (`TransactionServiceTest`,
  `CaisseServiceTest`, `EtatCivilServiceTest`, `UtilisateurServiceTest`…) ; les tests d'API de
  `database/test` vérifient l'ensemble contre une vraie base.
- Pour une refonte, `scripts/comparer-reponses-api.mjs` compare le JSON de toutes les routes de
  lecture entre deux versions branchées sur la même base : aucune réponse ne doit changer.
  `scripts/comparer-ecritures-api.mjs` fait de même pour une suite d'écritures (base locale
  jetable seulement).

## Développement local

`docker-compose.dev.yml` démarre PostgreSQL et Redis.

```bash
make backend-local   # base, migrations, données de démonstration, API
make front-local     # interface Angular
```

## Intégration et déploiement

| Workflow | Rôle |
|---|---|
| `spring-ci.yml` | Tests d'API (base migrée par Flyway), construction de l'image backend |
| `front-angular-ci.yml` | Lint, build, tests, audit des dépendances, image |
| `e2e.yml` | Parcours Playwright sur l'interface et l'API réelles |
| `deploy.yml` | Vérifie, construit, sauvegarde la base, puis déploie |
| `rollback.yml` | Revient à une version précédente |
| `backup.yml`, `disaster-recovery.yml` | Sauvegardes et exercice de restauration |

Les procédures d'exploitation sont dans [RUNBOOK_PRODUCTION.md](./RUNBOOK_PRODUCTION.md).
