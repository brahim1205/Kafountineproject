package sn.kafountine.gestionmunicipale.modules.marche;

import static sn.kafountine.gestionmunicipale.shared.validation.Saisie.TROP_LONG;
import static sn.kafountine.gestionmunicipale.shared.validation.Saisie.rogne;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import sn.kafountine.gestionmunicipale.shared.validation.Annee;
import sn.kafountine.gestionmunicipale.shared.validation.DateLisible;
import sn.kafountine.gestionmunicipale.shared.validation.Identifiant;
import sn.kafountine.gestionmunicipale.shared.validation.ModePaiement;
import sn.kafountine.gestionmunicipale.shared.validation.ValeurParmi;

/** Corps de POST /api/v1/marche/paiements : le loyer d'une place pour une période. */
public record PaiementPlace(
    @NotNull(message = "Identifiant invalide") @Identifiant String placeId,
    @NotNull(message = "Valeur positive requise") @Positive(message = "Valeur positive requise") Double montant,
    @Size(max = 120, message = TROP_LONG) String reference,
    @NotBlank(message = "Période requise") @Size(max = 80, message = "Période requise (max 80)") String periode,
    @ValeurParmi({"PAYE", "EN_ATTENTE", "ANNULE"}) String statut,
    @Size(max = 50, message = TROP_LONG) @DateLisible String datePaiement,
    @ModePaiement String modePaiement,
    @Annee Integer year) {

  public PaiementPlace {
    reference = rogne(reference);
    periode = rogne(periode);
    datePaiement = rogne(datePaiement);
  }

  MarcheService.PaymentInput versEntree() {
    return new MarcheService.PaymentInput(placeId, montant, reference, periode, statut, datePaiement, year, modePaiement);
  }
}
