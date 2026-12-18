package sn.kafountine.gestionmunicipale.modules.budget;

import static sn.kafountine.gestionmunicipale.shared.validation.Saisie.TROP_LONG;
import static sn.kafountine.gestionmunicipale.shared.validation.Saisie.rogne;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import sn.kafountine.gestionmunicipale.shared.validation.Annee;
import sn.kafountine.gestionmunicipale.shared.validation.Montant;

/** Corps de POST /api/v1/budget/lignes. */
public record LigneCreation(
    @NotBlank(message = "Code requis") @Size(max = 40, message = "Code requis (max 40)") String code,
    @NotBlank(message = "Libellé requis") @Size(max = 160, message = "Libellé requis (max 160)") String libelle,
    @Size(max = 255, message = TROP_LONG) String description,
    @NotNull(message = LigneCreation.POSITIF) @Montant(message = LigneCreation.POSITIF) Double prevu,
    @Montant(message = LigneCreation.POSITIF) Double depense,
    @Annee Integer year) {

  static final String POSITIF = "Valeur positive ou nulle requise";

  public LigneCreation {
    code = rogne(code);
    libelle = rogne(libelle);
    description = rogne(description);
  }

  BudgetService.LineInput versEntree() {
    return new BudgetService.LineInput(code, libelle, description, description != null, prevu, depense, year);
  }
}
