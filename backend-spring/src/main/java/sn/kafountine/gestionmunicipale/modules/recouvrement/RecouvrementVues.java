package sn.kafountine.gestionmunicipale.modules.recouvrement;

import java.util.List;
import java.util.Map;

/** Réponses de l'API de recouvrement : DTO typés. */
public final class RecouvrementVues {
  private RecouvrementVues() {}

  /** Somme due : cotisations d'une moto (MOTO) ou loyer d'une place (MARCHE). */
  public record Impaye(String type, Object id, Object reference, String libelle, Object contribuableId, String contribuable, Object telephone,
      double montant, String echeance) {}

  public record Impayes(double total, double montantMotos, double montantMarche, int nombre, List<Impaye> lignes) {}

  public record Operation(Object source, Object numero, Object libelle, double montant, String date) {}

  public record Situation(RecouvrementRepository.Fiche contribuable, int year, double totalPaye, double totalDu, Map<String, Double> parSource,
      List<Operation> operations, List<Impaye> impayes) {}
}
