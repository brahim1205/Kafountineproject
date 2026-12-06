package sn.kafountine.gestionmunicipale.modules.utilisateurs;

import java.time.Instant;
import java.util.List;
import org.springframework.stereotype.Repository;
import sn.kafountine.gestionmunicipale.shared.domain.Compte;
import sn.kafountine.gestionmunicipale.shared.persistence.Db;
import sn.kafountine.gestionmunicipale.shared.persistence.Sql;

/** Implémentation JDBC de {@link UtilisateurRepository}. */
@Repository
public class JdbcUtilisateurRepository implements UtilisateurRepository {
  private final Db db;

  public JdbcUtilisateurRepository(Db db) {
    this.db = db;
  }

  @Override
  public Compte parId(String id) {
    return Compte.depuis(db.one("SELECT * FROM \"User\" WHERE \"id\" = :id", Db.params("id", id)));
  }

  @Override
  public Compte parEmail(String email) {
    return Compte.depuis(db.one("SELECT * FROM \"User\" WHERE \"email\" = :email", Db.params("email", email)));
  }

  @Override
  public List<Compte> rechercher(String terme) {
    String where = terme.isEmpty() ? "" : """
        WHERE "email" ILIKE :like OR "nom" ILIKE :like OR "prenom" ILIKE :like OR "telephone" ILIKE :like
        """;
    return db.list("SELECT * FROM \"User\" " + where + " ORDER BY \"role\" ASC, \"nom\" ASC, \"prenom\" ASC",
        Db.params("like", Sql.contient(terme))).stream().map(Compte::depuis).toList();
  }

  @Override
  public void inserer(String id, Fiche c, String motDePasseHache, Instant now) {
    db.update("""
        INSERT INTO "User" ("id", "email", "password", "nom", "prenom", "role", "telephone", "isActive", "createdAt", "updatedAt")
        VALUES (:id, :email, :password, :nom, :prenom, :role, :telephone, true, :now, :now)
        """, Db.params("id", id, "email", c.email(), "password", motDePasseHache, "nom", c.nom(), "prenom", c.prenom(),
        "role", c.role(), "telephone", c.telephone(), "now", now));
  }

  @Override
  public void modifier(String id, Fiche c, String motDePasseHache) {
    db.update("""
        UPDATE "User" SET "email" = :email, "nom" = :nom, "prenom" = :prenom, "role" = :role, "telephone" = :telephone,
          "isActive" = :isActive, "password" = COALESCE(:password, "password"), "updatedAt" = CURRENT_TIMESTAMP
        WHERE "id" = :id
        """, Db.params("id", id, "email", c.email(), "nom", c.nom(), "prenom", c.prenom(), "role", c.role(), "telephone", c.telephone(),
        "isActive", c.isActive(), "password", motDePasseHache));
  }

  @Override
  public long nombreDeTickets(String agentId) {
    return db.count("SELECT COUNT(*) FROM \"Transaction\" WHERE \"agentId\" = :id", Db.params("id", agentId));
  }

  @Override
  public void desactiver(String id) {
    db.update("UPDATE \"User\" SET \"isActive\" = false, \"updatedAt\" = CURRENT_TIMESTAMP WHERE \"id\" = :id", Db.params("id", id));
  }

  @Override
  public void supprimer(String id) {
    db.update("DELETE FROM \"User\" WHERE \"id\" = :id", Db.params("id", id));
  }
}
