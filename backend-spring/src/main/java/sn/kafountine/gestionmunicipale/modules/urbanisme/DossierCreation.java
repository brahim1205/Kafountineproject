package sn.kafountine.gestionmunicipale.modules.urbanisme;

import static sn.kafountine.gestionmunicipale.shared.validation.Saisie.TROP_LONG;
import static sn.kafountine.gestionmunicipale.shared.validation.Saisie.rogne;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import sn.kafountine.gestionmunicipale.shared.validation.Annee;
import sn.kafountine.gestionmunicipale.shared.validation.Identifiant;
import sn.kafountine.gestionmunicipale.shared.validation.ModePaiement;
import sn.kafountine.gestionmunicipale.shared.validation.Montant;
import sn.kafountine.gestionmunicipale.shared.validation.ValeurParmi;

/** Corps de POST /api/v1/urbanisme : nouveau dossier. Le montant est recalculé par le service sur le tarif officiel. */
public record DossierCreation(
    @NotNull(message = "Identifiant invalide") @Identifiant String contribuableId,
    @NotBlank(message = "Type requis") @Size(max = 120, message = "Type requis (max 120)") String type,
    @Size(max = 500, message = TROP_LONG) String description,
    @Montant(message = "Valeur positive ou nulle requise") Double surface,
    @Size(max = 255, message = TROP_LONG) String localisation,
    @Size(max = 120, message = TROP_LONG) String nature,
    @Montant(message = "Valeur positive ou nulle requise") Double montant,
    @ValeurParmi({"EN_ATTENTE", "VALIDE", "REJETE"}) String statut,
    // Accepté pour compatibilité avec le front ; l'année d'un dossier est celle de sa création.
    @Annee Integer year,
    @ModePaiement String modePaiement) {

  public DossierCreation {
    type = rogne(type);
    description = rogne(description);
    localisation = rogne(localisation);
    nature = rogne(nature);
  }

  UrbanismeService.Input versEntree() {
    return new UrbanismeService.Input(contribuableId, type, description, surface, localisation, nature, montant, statut,
        description != null, localisation != null, nature != null, modePaiement);
  }
}
