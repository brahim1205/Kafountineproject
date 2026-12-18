package sn.kafountine.gestionmunicipale.shared.config;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Arrays;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationVersion;
import org.flywaydb.core.api.configuration.FluentConfiguration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.flyway.FlywayConfigurationCustomizer;
import org.springframework.boot.autoconfigure.flyway.FlywayMigrationStrategy;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Migrations du schéma par Flyway : fichiers SQL versionnés de {@code src/main/resources/db/migration}
 * ({@code V<horodatage>__<description>.sql}), appliqués dans l'ordre et une seule fois, notés dans la table
 * {@code flyway_schema_history}. Spring Boot les applique au démarrage, avant JPA ; la commande
 * {@code java -jar app.jar migrer} fait la même chose sans démarrer le serveur (déploiement, CI).
 *
 * <p>Reprise d'une base créée par Prisma Migrate : les migrations jusqu'à {@link #REPRISE} sont celles de Prisma,
 * déjà appliquées en production. Si la base n'a pas encore d'historique Flyway mais a celui de Prisma, et que les
 * deux listes concordent exactement, Flyway pose une ligne de départ (baseline) à cette version sans rien
 * rejouer. Sinon le démarrage s'arrête, sans rien modifier, avec les versions en écart.
 */
@Configuration
public class MigrationsBase {
  /** Dernière migration écrite pour Prisma Migrate (base de production reprise par Flyway). */
  public static final String REPRISE = "20261218010000";
  private static final Logger LOG = LoggerFactory.getLogger(MigrationsBase.class);

  /** Réglages communs au démarrage et à la commande « migrer ». */
  static FluentConfiguration regler(FluentConfiguration configuration) {
    return configuration
        .locations("classpath:db/migration")
        .baselineVersion(REPRISE)
        .baselineDescription("Reprise des migrations Prisma")
        // Les fichiers SQL sont exécutés tels quels : pas de substitution de ${…}.
        .placeholderReplacement(false);
  }

  @Bean
  public FlywayConfigurationCustomizer reglagesFlyway() {
    return MigrationsBase::regler;
  }

  @Bean
  public FlywayMigrationStrategy strategieMigrations() {
    return MigrationsBase::migrer;
  }

  /** Commande {@code migrer} : applique les migrations puis rend la main, sans serveur web. */
  public static void executer() {
    // Hors de Spring Boot, Logback n'est pas réglé : journal au niveau INFO, comme au démarrage normal.
    ((ch.qos.logback.classic.Logger) LoggerFactory.getLogger(Logger.ROOT_LOGGER_NAME)).setLevel(ch.qos.logback.classic.Level.INFO);
    try (var dataSource = DataConfig.creerDataSource()) {
      migrer(regler(Flyway.configure()).dataSource(dataSource).load());
    }
  }

  static void migrer(Flyway flyway) {
    reprendreHistoriquePrisma(flyway);
    var resultat = flyway.migrate();
    LOG.info("Migrations Flyway : {} appliquée(s), schéma en version {}", resultat.migrationsExecuted,
        resultat.targetSchemaVersion != null ? resultat.targetSchemaVersion : flyway.info().current().getVersion());
  }

  static void reprendreHistoriquePrisma(Flyway flyway) {
    if (flyway.info().applied().length > 0) return; // historique Flyway déjà présent
    DataSource dataSource = flyway.getConfiguration().getDataSource();
    try (Connection connexion = dataSource.getConnection(); Statement requete = connexion.createStatement()) {
      if (!valeur(requete, "SELECT to_regclass('\"_prisma_migrations\"') IS NOT NULL")) return; // base neuve : Flyway applique tout
      if (valeur(requete, "SELECT count(*) > 0 FROM \"_prisma_migrations\" WHERE finished_at IS NULL AND rolled_back_at IS NULL")) {
        throw new IllegalStateException("Reprise Flyway impossible : une migration Prisma est inachevée dans la base.");
      }
      Set<String> enBase = new TreeSet<>();
      try (ResultSet lignes = requete.executeQuery(
          "SELECT migration_name FROM \"_prisma_migrations\" WHERE finished_at IS NOT NULL AND rolled_back_at IS NULL")) {
        while (lignes.next()) enBase.add(lignes.getString(1).split("_", 2)[0]);
      }
      MigrationVersion reprise = MigrationVersion.fromVersion(REPRISE);
      Set<String> attendues = Arrays.stream(flyway.info().all())
          .map(migration -> migration.getVersion())
          .filter(version -> version != null && version.compareTo(reprise) <= 0)
          .map(MigrationVersion::getVersion)
          .collect(Collectors.toCollection(TreeSet::new));
      if (!enBase.equals(attendues)) {
        Set<String> manquantes = new TreeSet<>(attendues);
        manquantes.removeAll(enBase);
        Set<String> inconnues = new TreeSet<>(enBase);
        inconnues.removeAll(attendues);
        throw new IllegalStateException("Reprise Flyway impossible : historique Prisma différent des migrations jusqu'à "
            + REPRISE + " (absentes de la base : " + manquantes + ", inconnues du code : " + inconnues + ").");
      }
      LOG.info("Reprise de l'historique Prisma : {} migrations concordantes, ligne de départ Flyway en {}", enBase.size(), REPRISE);
      flyway.baseline();
    } catch (SQLException erreur) {
      throw new IllegalStateException("Reprise Flyway impossible : lecture de l'historique Prisma.", erreur);
    }
  }

  private static boolean valeur(Statement requete, String sql) throws SQLException {
    try (ResultSet ligne = requete.executeQuery(sql)) {
      return ligne.next() && ligne.getBoolean(1);
    }
  }
}
