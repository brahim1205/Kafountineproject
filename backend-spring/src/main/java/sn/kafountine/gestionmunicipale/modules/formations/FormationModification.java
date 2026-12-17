package sn.kafountine.gestionmunicipale.modules.formations;

import static sn.kafountine.gestionmunicipale.shared.validation.Saisie.TROP_LONG;
import static sn.kafountine.gestionmunicipale.shared.validation.Saisie.rogne;

import jakarta.validation.constraints.Size;
import sn.kafountine.gestionmunicipale.shared.validation.Annee;
import sn.kafountine.gestionmunicipale.shared.validation.DateLisible;
import sn.kafountine.gestionmunicipale.shared.validation.Montant;
import sn.kafountine.gestionmunicipale.shared.validation.ValeurParmi;

/** Corps de PUT /api/v1/formations/{id}. Un champ absent garde sa valeur. */
public record FormationModification(
    @Size(max = 120, message = TROP_LONG) String nom,
    @Size(max = 120, message = TROP_LONG) String domaine,
    @Size(max = 60, message = TROP_LONG) String duree,
    @Size(max = 120, message = TROP_LONG) String responsable,
    @Montant(message = FormationCreation.POSITIF) Double budget,
    @Size(max = 50, message = TROP_LONG) @DateLisible String dateDebut,
    @Size(max = 50, message = TROP_LONG) @DateLisible String dateFin,
    @ValeurParmi({"PLANIFIEE", "EN_COURS", "TERMINEE", "ANNULEE"}) String statut,
    @Annee Integer year) {

  public FormationModification {
    nom = rogne(nom);
    domaine = rogne(domaine);
    duree = rogne(duree);
    responsable = rogne(responsable);
    dateDebut = rogne(dateDebut);
    dateFin = rogne(dateFin);
  }

  FormationService.FormationInput versEntree() {
    return new FormationService.FormationInput(nom, domaine, duree, responsable, budget, dateDebut, dateFin, statut, year);
  }
}
