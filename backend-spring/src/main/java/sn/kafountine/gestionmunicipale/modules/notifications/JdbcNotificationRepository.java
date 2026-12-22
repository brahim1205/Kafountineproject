package sn.kafountine.gestionmunicipale.modules.notifications;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Repository;
import sn.kafountine.gestionmunicipale.shared.persistence.Db;

/** Implémentation JDBC de {@link NotificationRepository}. */
@Repository
public class JdbcNotificationRepository implements NotificationRepository {
  private final Db db;

  public JdbcNotificationRepository(Db db) {
    this.db = db;
  }

  @Override
  public long compter(int year) {
    return db.count("SELECT COUNT(*)::bigint AS count FROM \"AppNotification\" WHERE \"year\" = :year", Db.params("year", year));
  }

  @Override
  public void insererDepart(int year, Instant now, String messageAnnee) {
    String sql = "INSERT INTO \"AppNotification\" (\"id\",\"userId\",\"type\",\"titre\",\"message\",\"montant\",\"contribuable\",\"agent\",\"lu\",\"readAt\",\"year\",\"createdAt\",\"updatedAt\")"
        + " VALUES (:id1, NULL, 'alerte', 'Suivi recouvrement', 'Vérifier les transactions en attente du mois courant.', NULL, NULL, NULL, false, NULL, :year, :now, :now),"
        + " (:id2, NULL, 'info', 'Sauvegarde recommandée', 'Planifier une sauvegarde applicative avant le prochain déploiement.', NULL, NULL, NULL, false, NULL, :year, :now, :now),"
        + " (:id3, NULL, 'succes', 'Année active', :message, NULL, NULL, NULL, false, NULL, :year, :now, :now)";
    db.update(sql, Db.params("id1", Db.uuid(), "id2", Db.uuid(), "id3", Db.uuid(), "year", year, "now", Timestamp.from(now), "message", messageAnnee));
  }

  @Override
  public List<Notification> visibles(int year, int limit, String userId) {
    return db.list("SELECT * FROM \"AppNotification\" WHERE \"year\" = :year AND (\"userId\" IS NULL OR \"userId\" = :userId) ORDER BY \"createdAt\" DESC LIMIT :limit",
        Db.params("year", year, "limit", limit, "userId", userId)).stream()
        .map(r -> new Notification(Db.str(r, "id"), Db.str(r, "userId"), Db.str(r, "type"), Db.str(r, "titre"), Db.str(r, "message"),
            r.get("montant") == null ? null : Db.num(r, "montant"), Db.str(r, "contribuable"), Db.str(r, "agent"),
            r.get("lu") instanceof Boolean b ? b : null, Db.date(r, "createdAt")))
        .toList();
  }

  @Override
  public int marquerLue(String id, String userId) {
    return db.update("UPDATE \"AppNotification\" SET \"lu\" = true, \"readAt\" = CURRENT_TIMESTAMP, \"updatedAt\" = CURRENT_TIMESTAMP WHERE \"id\" = :id AND (\"userId\" IS NULL OR \"userId\" = :userId)",
        Db.params("id", id, "userId", userId));
  }

  @Override
  public void marquerToutesLues(int year, String userId) {
    db.update("UPDATE \"AppNotification\" SET \"lu\" = true, \"readAt\" = CURRENT_TIMESTAMP, \"updatedAt\" = CURRENT_TIMESTAMP WHERE \"year\" = :year AND \"lu\" = false AND (\"userId\" IS NULL OR \"userId\" = :userId)",
        Db.params("year", year, "userId", userId));
  }

  @Override
  public List<String> insererPourRoles(Set<String> roles, String type, String titre, String message, Double montant, String contribuable,
      String agent, int year, Instant now) {
    if (roles.isEmpty()) return List.of();
    return db.list("""
        INSERT INTO "AppNotification" ("id","userId","type","titre","message","montant","contribuable","agent","lu","readAt","year","createdAt","updatedAt")
        SELECT gen_random_uuid()::text, u."id", :type, :titre, :message, :montant, :contribuable, :agent, false, NULL, :year, :now, :now
        FROM "User" u WHERE u."role"::text IN (:roles) AND u."isActive" = true
        RETURNING "userId"
        """, Db.params("type", type, "titre", titre, "message", message, "montant", montant, "contribuable", contribuable, "agent", agent,
            "year", year, "now", Timestamp.from(now), "roles", roles)).stream().map(r -> Db.str(r, "userId")).toList();
  }

  @Override
  public List<Integer> annees() {
    List<Integer> years = new ArrayList<>();
    for (Map<String, Object> row : db.list("""
        SELECT DISTINCT "year"::int AS "year" FROM "Transaction"
        UNION SELECT DISTINCT "year"::int AS "year" FROM "BudgetLine"
        UNION SELECT DISTINCT "year"::int AS "year" FROM "BudgetRequest"
        UNION SELECT DISTINCT "year"::int AS "year" FROM "AuditLog"
        UNION SELECT DISTINCT "year"::int AS "year" FROM "EtatCivilRequest"
        UNION SELECT DISTINCT "year"::int AS "year" FROM "UrbanismeCase"
        UNION SELECT DISTINCT "year"::int AS "year" FROM "MarketPlace"
        UNION SELECT DISTINCT "year"::int AS "year" FROM "MotoRegistration"
        UNION SELECT DISTINCT "year"::int AS "year" FROM "TrainingProgram"
        UNION SELECT DISTINCT "year"::int AS "year" FROM "Fisherman"
        UNION SELECT DISTINCT "year"::int AS "year" FROM "AppNotification"
        ORDER BY "year" DESC
        """)) {
      years.add((int) Db.num(row, "year"));
    }
    return years;
  }
}
