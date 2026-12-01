package sn.kafountine.gestionmunicipale.modules.utilisateurs;

import java.time.Instant;
import java.util.List;
import org.springframework.stereotype.Repository;
import sn.kafountine.gestionmunicipale.shared.domain.Compte;
import sn.kafountine.gestionmunicipale.shared.persistence.Db;
import sn.kafountine.gestionmunicipale.shared.persistence.Sql;

/** Accès SQL aux comptes ("User"). Le mot de passe n'y circule que sous forme de hachage. */
@Repository
public class UtilisateurRepository {
  /** Valeurs d'un compte à écrire. */
  public record Fiche(String email, String nom, String prenom, String role, String telephone, boolean isActive) {}

  private final Db db;

  public UtilisateurRepository(Db db) {
    this.db = db;
  }

  public Compte parId(String id) {
    return Compte.depuis(db.one("SELECT * FROM \"User\" WHERE \"id\" = :id", Db.params("id", id)));
  }

  public Compte parEmail(String email) {
    return Compte.depuis(db.one("SELECT * FROM \"User\" WHERE \"email\" = :email", Db.params("email", email)));
  }

  /** Comptes dont l'email, le nom, le prénom ou le téléphone contient le terme (tous si vide). */
  public List<Compte> rechercher(String terme) {
    String where = terme.isEmpty() ? "" : """
        WHERE "email" ILIKE :like OR "nom" ILIKE :like OR "prenom" ILIKE :like OR "telephone" ILIKE :like
        """;
    return db.list("SELECT * FROM \"User\" " + where + " ORDER BY \"role\" ASC, \"nom\" ASC, \"prenom\" ASC",
        Db.params("like", "%" + Sql.escapeLike(terme) + "%")).stream().map(Compte::depuis).toList();
  }

  /** Nouveau compte actif. */
  public void inserer(String id, Fiche c, String motDePasseHache, Instant now) {
    db.update("""
        INSERT INTO "User" ("id", "email", "password", "nom", "prenom", "role", "telephone", "isActive", "createdAt", "updatedAt")
        VALUES (:id, :email, :password, :nom, :prenom, :role, :telephone, true, :now, :now)
        """, Db.params("id", id, "email", c.email(), "password", motDePasseHache, "nom", c.nom(), "prenom", c.prenom(),
        "role", c.role(), "telephone", c.telephone(), "now", now));
  }

  /** Met à jour le compte ; le mot de passe n'est changé que si un hachage est fourni. */
  public void modifier(String id, Fiche c, String motDePasseHache) {
    db.update("""
        UPDATE "User" SET "email" = :email, "nom" = :nom, "prenom" = :prenom, "role" = :role, "telephone" = :telephone,
          "isActive" = :isActive, "password" = COALESCE(:password, "password"), "updatedAt" = CURRENT_TIMESTAMP
        WHERE "id" = :id
        """, Db.params("id", id, "email", c.email(), "nom", c.nom(), "prenom", c.prenom(), "role", c.role(), "telephone", c.telephone(),
        "isActive", c.isActive(), "password", motDePasseHache));
  }

  public long nombreDeTickets(String agentId) {
    return db.count("SELECT COUNT(*) FROM \"Transaction\" WHERE \"agentId\" = :id", Db.params("id", agentId));
  }

  public void desactiver(String id) {
    db.update("UPDATE \"User\" SET \"isActive\" = false, \"updatedAt\" = CURRENT_TIMESTAMP WHERE \"id\" = :id", Db.params("id", id));
  }

  public void supprimer(String id) {
    db.update("DELETE FROM \"User\" WHERE \"id\" = :id", Db.params("id", id));
  }
}
