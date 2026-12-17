package sn.kafountine.gestionmunicipale.modules.incidents;

import static sn.kafountine.gestionmunicipale.shared.validation.Saisie.TROP_LONG;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import sn.kafountine.gestionmunicipale.shared.validation.ValeurParmi;

/** Corps de PATCH /api/v1/incidents/{id} : suivi d'un incident technique, avec une note facultative. */
public record MiseAJourIncident(
    @NotNull(message = "Option invalide : une valeur parmi \"nouveau\"|\"en_cours\"|\"traite\" attendue")
    @ValeurParmi({"nouveau", "en_cours", "traite"}) String statut,
    @Size(max = 1000, message = TROP_LONG) String note) {

  public MiseAJourIncident {
    // Une note vide ou faite d'espaces vaut « pas de note ».
    note = note == null || note.isBlank() ? null : note.strip();
  }
}
