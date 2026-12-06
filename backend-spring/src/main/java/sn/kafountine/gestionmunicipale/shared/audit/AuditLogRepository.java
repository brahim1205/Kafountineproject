package sn.kafountine.gestionmunicipale.shared.audit;

import sn.kafountine.gestionmunicipale.shared.text.Texte;

/** Écriture du journal d'audit ("AuditLog") et identité des comptes qui y figurent. */
public interface AuditLogRepository {
  record Entree(String userId, String userName, String role, String action, String module, String details, String status, String ip) {}

  /** Auteur d'une action, tel qu'il est inscrit au journal. */
  record Auteur(String id, String nom, String prenom, String role) {
    /** Prénom et nom, comme dans le journal. */
    public String nomAffiche() {
      return Texte.nomComplet(prenom, nom);
    }
  }

  /** Compte (id, nom, prénom, rôle), null s'il n'existe pas. */
  Auteur compte(String userId);

  /** Ajoute l'entrée dans la transaction en cours, horodatée par la base. */
  void ecrire(Entree e);
}
