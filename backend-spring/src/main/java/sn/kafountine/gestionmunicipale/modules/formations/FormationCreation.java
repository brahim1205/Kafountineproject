package sn.kafountine.gestionmunicipale.modules.formations;

import static sn.kafountine.gestionmunicipale.shared.validation.Saisie.rogne;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import sn.kafountine.gestionmunicipale.shared.validation.Annee;
import sn.kafountine.gestionmunicipale.shared.validation.DateLisible;
import sn.kafountine.gestionmunicipale.shared.validation.Montant;
import sn.kafountine.gestionmunicipale.shared.validation.ValeurParmi;

/** Corps de POST /api/v1/formations. */
public record FormationCreation(
    @NotBlank(message = "Nom requis") @Size(max = 120, message = "Nom requis (max 120)") String nom,
    @NotBlank(message = "Domaine requis") @Size(max = 120, message = "Domaine requis (max 120)") String domaine,
    @NotBlank(message = "Durée requise") @Size(max = 60, message = "Durée requise (max 60)") String duree,
    @NotBlank(message = "Responsable requis") @Size(max = 120, message = "Responsable requis (max 120)") String responsable,
    @NotNull(message = FormationCreation.POSITIF) @Montant(message = FormationCreation.POSITIF) Double budget,
    @NotBlank(message = "Date invalide") @Size(max = 50, message = "Date invalide (max 50)") @DateLisible String dateDebut,
    @NotBlank(message = "Date invalide") @Size(max = 50, message = "Date invalide (max 50)") @DateLisible String dateFin,
    @ValeurParmi({"PLANIFIEE", "EN_COURS", "TERMINEE", "ANNULEE"}) String statut,
    @Annee Integer year) {

  static final String POSITIF = "Valeur positive ou nulle requise";

  public FormationCreation {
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
