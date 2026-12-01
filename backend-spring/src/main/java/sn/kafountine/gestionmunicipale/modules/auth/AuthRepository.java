package sn.kafountine.gestionmunicipale.modules.auth;

import java.time.Instant;
import java.time.Year;
import java.util.List;
import org.springframework.stereotype.Repository;
import sn.kafountine.gestionmunicipale.shared.domain.Compte;
import sn.kafountine.gestionmunicipale.shared.persistence.Db;

/** Comptes pour l'authentification ("User") et alertes de réinitialisation adressées aux administrateurs. */
@Repository
public class AuthRepository {
  private final Db db;

  public AuthRepository(Db db) {
    this.db = db;
  }

  public Compte parEmail(String email) {
    return Compte.depuis(db.one("SELECT * FROM \"User\" WHERE \"email\" = :email", Db.params("email", email)));
  }

  public Compte parId(String id) {
    return Compte.depuis(db.one("SELECT * FROM \"User\" WHERE \"id\" = :id", Db.params("id", id)));
  }

  public void changerMotDePasse(String id, String hash) {
    db.update("UPDATE \"User\" SET \"password\" = :hash, \"updatedAt\" = CURRENT_TIMESTAMP WHERE \"id\" = :id", Db.params("id", id, "hash", hash));
  }

  /** Identifiants des administrateurs et super administrateurs actifs. */
  public List<String> administrateursActifs() {
    return db.list("SELECT \"id\" FROM \"User\" WHERE \"role\" IN ('ADMIN', 'SUPER_ADMIN') AND \"isActive\" = true", Db.params()).stream()
        .map(r -> Db.str(r, "id")).toList();
  }

  /** Notification « Réinitialisation mot de passe » pour un administrateur. */
  public void alerterReinitialisation(String adminId, String message, String agent, Instant now) {
    db.update("""
        INSERT INTO "AppNotification" ("id","userId","type","titre","message","montant","contribuable","agent","lu","readAt","year","createdAt","updatedAt")
        VALUES (:id, :userId, 'alerte', 'Réinitialisation mot de passe', :message, NULL, NULL, :agent, false, NULL, :year, :now, :now)
        """, Db.params("id", Db.uuid(), "userId", adminId, "message", message, "agent", agent, "year", Year.now().getValue(), "now", now));
  }
}
