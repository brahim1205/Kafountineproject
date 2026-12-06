package sn.kafountine.gestionmunicipale.shared.audit;

/** Journal d'audit : chaque action sensible y est inscrite avec son auteur. Implémentation : {@link JournalAuditTrail}. */
public interface AuditTrail {
  void record(Actor actor, String action, String module, String details);

  void record(Actor actor, String action, String module, String details, String status);

  /** Nom affiché d'un agent (PrismaActorDirectory). */
  String displayName(String userId);
}
