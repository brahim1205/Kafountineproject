package sn.kafountine.gestionmunicipale.modules.budget;

import static sn.kafountine.gestionmunicipale.shared.validation.Saisie.rogne;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import sn.kafountine.gestionmunicipale.shared.validation.Annee;

/** Corps de POST /api/v1/budget/demandes : une demande de dépense d'un service. */
public record DemandeBudgetCreation(
    @NotBlank(message = "Service requis") @Size(max = 120, message = "Service requis (max 120)") String service,
    @NotBlank(message = "Description requise") @Size(max = 255, message = "Description requise (max 255)") String description,
    @NotNull(message = DemandeBudgetCreation.POSITIF) @Positive(message = DemandeBudgetCreation.POSITIF) Double montant,
    @Annee Integer year) {

  static final String POSITIF = "Valeur positive requise";

  public DemandeBudgetCreation {
    service = rogne(service);
    description = rogne(description);
  }

  BudgetService.RequestInput versEntree() {
    return new BudgetService.RequestInput(service, description, montant, null, null, false, year);
  }
}
