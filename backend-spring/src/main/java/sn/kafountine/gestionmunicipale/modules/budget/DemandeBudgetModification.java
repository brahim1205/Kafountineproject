package sn.kafountine.gestionmunicipale.modules.budget;

import static sn.kafountine.gestionmunicipale.shared.validation.Saisie.TROP_LONG;
import static sn.kafountine.gestionmunicipale.shared.validation.Saisie.rogne;

import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import sn.kafountine.gestionmunicipale.shared.validation.ValeurParmi;

/** Corps de PUT /api/v1/budget/demandes/{id} : correction ou décision (APPROUVE, REJETE) avec son motif. */
public record DemandeBudgetModification(
    @Size(max = 120, message = TROP_LONG) String service,
    @Size(max = 255, message = TROP_LONG) String description,
    @Positive(message = DemandeBudgetCreation.POSITIF) Double montant,
    @ValeurParmi({"EN_ATTENTE", "APPROUVE", "REJETE"}) String statut,
    @Size(max = 255, message = TROP_LONG) String motif) {

  public DemandeBudgetModification {
    service = rogne(service);
    description = rogne(description);
    motif = rogne(motif);
  }

  BudgetService.RequestInput versEntree() {
    return new BudgetService.RequestInput(service, description, montant, statut, motif, motif != null, null);
  }
}
