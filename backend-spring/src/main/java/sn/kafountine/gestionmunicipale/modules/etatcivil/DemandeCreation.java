package sn.kafountine.gestionmunicipale.modules.etatcivil;

import static sn.kafountine.gestionmunicipale.shared.validation.Saisie.TROP_LONG;
import static sn.kafountine.gestionmunicipale.shared.validation.Saisie.rogne;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import sn.kafountine.gestionmunicipale.shared.validation.Annee;
import sn.kafountine.gestionmunicipale.shared.validation.Identifiant;
import sn.kafountine.gestionmunicipale.shared.validation.ModePaiement;
import sn.kafountine.gestionmunicipale.shared.validation.Montant;
import sn.kafountine.gestionmunicipale.shared.validation.ValeurParmi;

/** Corps de POST /api/v1/etat-civil : demande d'acte. Le montant envoyé est recalculé par le service sur l'arrêté. */
public record DemandeCreation(
    @NotNull(message = "Identifiant invalide") @Identifiant String contribuableId,
    @NotBlank(message = "Type de document requis") @Size(max = 120, message = "Type de document requis (max 120)") String typeDocument,
    @NotNull(message = "Nombre d’exemplaires invalide") @Min(value = 1, message = "Nombre d’exemplaires invalide") Integer exemplaires,
    @NotNull(message = "Valeur positive ou nulle requise") @Montant(message = "Valeur positive ou nulle requise") Double montant,
    @ValeurParmi({"DELIVREE", "REJETEE", "EN_ATTENTE", "VALIDE", "REJETE"}) String statut,
    @Size(max = 500, message = TROP_LONG) String observations,
    // Accepté pour compatibilité avec le front ; l'année d'une demande est celle de sa création.
    @Annee Integer year,
    @ModePaiement String modePaiement) {

  public DemandeCreation {
    typeDocument = rogne(typeDocument);
    observations = rogne(observations);
  }

  EtatCivilService.Input versEntree() {
    return new EtatCivilService.Input(contribuableId, typeDocument, exemplaires, montant, statut, observations, observations != null, modePaiement);
  }
}
