package sn.kafountine.gestionmunicipale.modules.etatcivil;

import static sn.kafountine.gestionmunicipale.shared.validation.Saisie.TROP_LONG;
import static sn.kafountine.gestionmunicipale.shared.validation.Saisie.rogne;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import sn.kafountine.gestionmunicipale.shared.validation.Identifiant;
import sn.kafountine.gestionmunicipale.shared.validation.ModePaiement;
import sn.kafountine.gestionmunicipale.shared.validation.Montant;
import sn.kafountine.gestionmunicipale.shared.validation.ValeurParmi;

/** Corps de PUT /api/v1/etat-civil/{id}. Un champ absent garde sa valeur ; des observations « » les effacent. */
public record DemandeModification(
    @Identifiant String contribuableId,
    @Size(max = 120, message = TROP_LONG) String typeDocument,
    @Min(value = 1, message = "Nombre d’exemplaires invalide") Integer exemplaires,
    @Montant(message = "Valeur positive ou nulle requise") Double montant,
    @ValeurParmi({"DELIVREE", "REJETEE", "EN_ATTENTE", "VALIDE", "REJETE"}) String statut,
    @Size(max = 500, message = TROP_LONG) String observations,
    @ModePaiement String modePaiement) {

  public DemandeModification {
    typeDocument = rogne(typeDocument);
    observations = rogne(observations);
  }

  EtatCivilService.Input versEntree() {
    return new EtatCivilService.Input(contribuableId, typeDocument, exemplaires, montant, statut, observations, observations != null, modePaiement);
  }
}
