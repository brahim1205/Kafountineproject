package sn.kafountine.gestionmunicipale.shared.audit;

import java.util.Map;
import org.springframework.stereotype.Component;
import sn.kafountine.gestionmunicipale.shared.persistence.Db;

/**
 * Journal d'audit (PrismaAuditTrail / PrismaActorDirectory côté Node). Écrit dans la transaction en cours :
 * si l'écriture métier échoue, l'entrée d'audit est annulée avec elle, et inversement.
 */
@Component
public class AuditTrail {
  private final AuditLogRepository journal;

  public AuditTrail(AuditLogRepository journal) {
    this.journal = journal;
  }

  public void record(Actor actor, String action, String module, String details) {
    record(actor, action, module, details, "success");
  }

  public void record(Actor actor, String action, String module, String details, String status) {
    Map<String, Object> user = actor.userId() == null ? null
        : journal.compte(actor.userId());
    String userName = user == null ? "Système" : (Db.str(user, "prenom") + " " + Db.str(user, "nom")).trim();
    String role = user != null ? Db.str(user, "role") : actor.role() != null ? actor.role() : "SYSTEME";
    journal.ecrire(new AuditLogRepository.Entree(user == null ? null : Db.str(user, "id"), userName, role, action, module, details,
        status == null ? "success" : status, actor.ipAddress()));
  }

  /** Nom affiché d'un agent (PrismaActorDirectory). */
  public String displayName(String userId) {
    if (userId == null) return "Agent municipal";
    Map<String, Object> user = journal.compte(userId);
    return user == null ? "Agent municipal" : (Db.str(user, "prenom") + " " + Db.str(user, "nom")).trim();
  }
}
