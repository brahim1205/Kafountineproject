package sn.kafountine.gestionmunicipale.modules.rapports;

import static sn.kafountine.gestionmunicipale.shared.validation.Saisie.rogne;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import sn.kafountine.gestionmunicipale.shared.validation.Annee;
import sn.kafountine.gestionmunicipale.shared.validation.Montant;

/**
 * Corps de POST /api/v1/reports/report.pdf : chiffres du rapport annuel. {@code List<@Valid Ligne>} fait valider
 * chaque ligne : une erreur y est signalée avec son chemin (« modules.0.name »).
 */
public record RapportDemande(
    @NotNull(message = "Entrée invalide : entier attendu") @Annee Integer year,
    @NotNull(message = POSITIF) @Montant(message = POSITIF) Double total,
    @NotNull(message = POSITIF) @Montant(message = POSITIF) Double tauxRecouvrement,
    @NotNull(message = "Entrée invalide : entier attendu") @Min(value = 0, message = "Trop petit : nombre doit être >=0") Integer totalTransactions,
    @NotNull(message = "Entrée invalide : entier attendu") @Min(value = 0, message = "Trop petit : nombre doit être >=0") Integer totalContribuables,
    @NotNull(message = "Entrée invalide : tableau attendu") @Size(max = 50, message = "Trop grand : tableau doit avoir <=50 éléments")
    List<@Valid Module> modules,
    @NotNull(message = "Entrée invalide : tableau attendu") @Size(max = 100, message = "Trop grand : tableau doit avoir <=100 éléments")
    List<@Valid Contribuable> topContribuables) {

  static final String POSITIF = "Valeur positive ou nulle requise";

  /** Recette d'un module, avec son évolution facultative par rapport à l'année précédente. */
  public record Module(
      @NotBlank(message = "Module invalide") @Size(max = 120, message = "Module invalide (max 120)") String name,
      @NotNull(message = POSITIF) @Montant(message = POSITIF) Double amount,
      Double evolution) {
    public Module {
      name = rogne(name);
    }
  }

  /** Un des plus gros contribuables de l'année. */
  public record Contribuable(
      @NotBlank(message = "Contribuable invalide") @Size(max = 160, message = "Contribuable invalide (max 160)") String name,
      @NotNull(message = POSITIF) @Montant(message = POSITIF) Double amount) {
    public Contribuable {
      name = rogne(name);
    }
  }

  RapportService.ReportInput versEntree() {
    return new RapportService.ReportInput(year, total, tauxRecouvrement, totalTransactions, totalContribuables,
        modules.stream().map(m -> new RapportService.Module(m.name(), m.amount(), m.evolution())).toList(),
        topContribuables.stream().map(c -> new RapportService.Contribuable(c.name(), c.amount())).toList());
  }
}
