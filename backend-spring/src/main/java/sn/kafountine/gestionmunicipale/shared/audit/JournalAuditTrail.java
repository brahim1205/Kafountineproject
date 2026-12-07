package sn.kafountine.gestionmunicipale.shared.audit;

import org.springframework.stereotype.Component;

/**
 * Journal d'audit (PrismaAuditTrail / PrismaActorDirectory côté Node). Écrit dans la transaction en cours :
 * si l'écriture métier échoue, l'entrée d'audit est annulée avec elle, et inversement.
 */
@Component
public class JournalAuditTrail implements AuditTrail {
  private final AuditLogRepository journal;

  public JournalAuditTrail(AuditLogRepository journal) {
    this.journal = journal;
  }

  @Override
  public void record(Actor actor, String action, String module, String details) {
    record(actor, action, module, details, "success");
  }

  @Override
  public void record(Actor actor, String action, String module, String details, String status) {
    AuditLogRepository.Auteur user = actor.userId() == null ? null : journal.compte(actor.userId());
    String userName = user == null ? "Système" : user.nomAffiche();
    String role = user != null ? user.role() : actor.role() != null ? actor.role() : "SYSTEME";
    journal.ecrire(new AuditLogRepository.Entree(user == null ? null : user.id(), userName, role, action, module, details,
        status == null ? "success" : status, actor.ipAddress()));
  }

  /** Nom affiché d'un agent (PrismaActorDirectory). */
  @Override
  public String displayName(String userId) {
    if (userId == null) return "Agent municipal";
    AuditLogRepository.Auteur user = journal.compte(userId);
    return user == null ? "Agent municipal" : user.nomAffiche();
  }
}
