package sn.kafountine.gestionmunicipale.shared.audit;

/** Auteur d'une écriture, pour le journal d'audit. */
public record Actor(String userId, String role, String ipAddress) {
  public boolean estSuperAdmin() {
    return "SUPER_ADMIN".equalsIgnoreCase(role);
  }
}
