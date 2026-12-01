package sn.kafountine.gestionmunicipale.modules.verification;

/** Réponse publique de la vérification d'un reçu : aucune donnée personnelle. */
public final class VerificationVues {
  private VerificationVues() {}

  public record Recu(Object numero, Object service, String objet, double montant, String date, Object etat) {}
}
