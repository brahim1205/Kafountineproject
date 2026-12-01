package sn.kafountine.gestionmunicipale.shared.web;

import java.util.Map;
import org.springframework.stereotype.Repository;
import sn.kafountine.gestionmunicipale.shared.persistence.Db;

/** Clés d'idempotence ("IdempotencyKey") : une requête POST rejouée reçoit la réponse de la première. */
@Repository
public class IdempotencyRepository {
  private final Db db;

  public IdempotencyRepository(Db db) {
    this.db = db;
  }

  /** Réserve la clé ; faux si elle existait déjà (requête déjà reçue). */
  public boolean reserver(String key) {
    return db.update("""
        INSERT INTO "IdempotencyKey" ("key") VALUES (:key) ON CONFLICT ("key") DO NOTHING
        """, Db.params("key", key)) == 1;
  }

  /** Oublie les clés de plus de deux jours. */
  public void purger() {
    db.update("DELETE FROM \"IdempotencyKey\" WHERE \"createdAt\" < CURRENT_TIMESTAMP - INTERVAL '2 days'", Db.params());
  }

  public void memoriserReponse(String key, int status, String contentType, String body) {
    db.update("""
        UPDATE "IdempotencyKey" SET "status" = :status, "contentType" = :contentType, "body" = :body WHERE "key" = :key
        """, Db.params("key", key, "status", status, "contentType", contentType, "body", body));
  }

  public void liberer(String key) {
    db.update("DELETE FROM \"IdempotencyKey\" WHERE \"key\" = :key", Db.params("key", key));
  }

  /** Réponse mémorisée ; status vaut 0 tant que la première requête n'a pas répondu. */
  public record Reponse(int status, String contentType, String body) {}

  /** Réponse mémorisée, null si la clé n'existe plus. */
  public Reponse reponse(String key) {
    Map<String, Object> r = db.one("SELECT * FROM \"IdempotencyKey\" WHERE \"key\" = :key", Db.params("key", key));
    return r == null ? null : new Reponse((int) Db.num(r, "status"), Db.str(r, "contentType"), Db.str(r, "body"));
  }
}
