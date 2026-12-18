package sn.kafountine.gestionmunicipale.modules.budget;

import static sn.kafountine.gestionmunicipale.shared.validation.Saisie.TROP_LONG;
import static sn.kafountine.gestionmunicipale.shared.validation.Saisie.rogne;

import jakarta.validation.constraints.Size;
import sn.kafountine.gestionmunicipale.shared.validation.Annee;
import sn.kafountine.gestionmunicipale.shared.validation.Montant;

/**
 * Corps de PUT /api/v1/budget/lignes/{id}. Un champ absent garde sa valeur. La description s'efface par « » ou par
 * {@code null} : ce {@code null} explicite est lu dans le corps brut par le contrôleur.
 */
public record LigneModification(
    @Size(max = 40, message = TROP_LONG) String code,
    @Size(max = 160, message = TROP_LONG) String libelle,
    @Size(max = 255, message = TROP_LONG) String description,
    @Montant(message = LigneCreation.POSITIF) Double prevu,
    @Montant(message = LigneCreation.POSITIF) Double depense,
    @Annee Integer year) {

  public LigneModification {
    code = rogne(code);
    libelle = rogne(libelle);
    description = rogne(description);
  }

  /** {@code descriptionNulle} : le corps contient « "description": null ». */
  BudgetService.LineInput versEntree(boolean descriptionNulle) {
    return new BudgetService.LineInput(code, libelle, description, description != null || descriptionNulle, prevu, depense, year);
  }
}
