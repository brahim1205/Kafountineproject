package sn.kafountine.gestionmunicipale.modules.rapports;

/** Réponses de l'API des rapports : DTO typés. */
public final class RapportVues {
  private RapportVues() {}

  /** Ligne du journal des recettes et dépenses ; une dépense a un montant négatif. */
  public record Ligne(String id, String date, String person, String type, double amount, String description, String module) {}
}
