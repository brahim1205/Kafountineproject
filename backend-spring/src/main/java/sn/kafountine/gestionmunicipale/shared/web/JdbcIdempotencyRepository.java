package sn.kafountine.gestionmunicipale.shared.web;

import java.util.Map;
import org.springframework.stereotype.Repository;
import sn.kafountine.gestionmunicipale.shared.persistence.Db;

/** Implémentation JDBC de {@link IdempotencyRepository}. */
@Repository
public class JdbcIdempotencyRepository implements IdempotencyRepository {
  private final Db db;

  public JdbcIdempotencyRepository(Db db) {
    this.db = db;
  }

  @Override
  public boolean reserver(String key) {
    return db.update("""
        INSERT INTO "IdempotencyKey" ("key") VALUES (:key) ON CONFLICT ("key") DO NOTHING
        """, Db.params("key", key)) == 1;
  }

  @Override
  public void purger() {
    db.update("DELETE FROM \"IdempotencyKey\" WHERE \"createdAt\" < CURRENT_TIMESTAMP - INTERVAL '2 days'", Db.params());
  }

  @Override
  public void memoriserReponse(String key, int status, String contentType, String body) {
    db.update("""
        UPDATE "IdempotencyKey" SET "status" = :status, "contentType" = :contentType, "body" = :body WHERE "key" = :key
        """, Db.params("key", key, "status", status, "contentType", contentType, "body", body));
  }

  @Override
  public void liberer(String key) {
    db.update("DELETE FROM \"IdempotencyKey\" WHERE \"key\" = :key", Db.params("key", key));
  }

  @Override
  public Reponse reponse(String key) {
    Map<String, Object> r = db.one("SELECT * FROM \"IdempotencyKey\" WHERE \"key\" = :key", Db.params("key", key));
    return r == null ? null : new Reponse((int) Db.num(r, "status"), Db.str(r, "contentType"), Db.str(r, "body"));
  }
}
