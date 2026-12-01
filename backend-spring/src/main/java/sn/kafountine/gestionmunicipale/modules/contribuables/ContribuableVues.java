package sn.kafountine.gestionmunicipale.modules.contribuables;

import java.util.List;
import java.util.Map;

/** Réponses de l'API des contribuables : DTO typés, colonnes reprises telles que la base les rend. */
public final class ContribuableVues {
  private ContribuableVues() {}

  public record Contribuable(Object id, Object nin, Object nom, Object prenom, Object dateNaiss, Object lieuNaiss, Object adresse, Object telephone,
      Object email, Object profession, Object typeContribuable, Object zone, Object montantImpot, Object isActive, Object createdAt, Object updatedAt) {}

  public record Page(List<Contribuable> data, Map<String, Object> meta) {}

  /** Réponse de la vérification d'un numéro de téléphone avant création. */
  public record Telephone(boolean exists, Contribuable contribuable) {}

  public static Contribuable contribuable(Map<String, Object> c) {
    if (c == null) return null;
    return new Contribuable(c.get("id"), c.get("nin"), c.get("nom"), c.get("prenom"), c.get("dateNaiss"), c.get("lieuNaiss"), c.get("adresse"),
        c.get("telephone"), c.get("email"), c.get("profession"), c.get("typeContribuable"), c.get("zone"), c.get("montantImpot"), c.get("isActive"),
        c.get("createdAt"), c.get("updatedAt"));
  }
}
