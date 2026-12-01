package sn.kafountine.gestionmunicipale.modules.contribuables;

import java.util.List;
import java.util.Map;

/** Réponses de l'API des contribuables ; la fiche elle-même est {@link Contribuable}. */
public final class ContribuableVues {
  private ContribuableVues() {}

  public record Page(List<Contribuable> data, Map<String, Object> meta) {}

  /** Réponse de la vérification d'un numéro de téléphone avant création. */
  public record Telephone(boolean exists, Contribuable contribuable) {}
}
