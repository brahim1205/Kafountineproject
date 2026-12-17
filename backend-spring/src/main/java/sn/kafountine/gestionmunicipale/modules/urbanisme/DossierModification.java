package sn.kafountine.gestionmunicipale.modules.urbanisme;

import static sn.kafountine.gestionmunicipale.shared.validation.Saisie.TROP_LONG;
import static sn.kafountine.gestionmunicipale.shared.validation.Saisie.rogne;

import jakarta.validation.constraints.Size;
import sn.kafountine.gestionmunicipale.shared.validation.Annee;
import sn.kafountine.gestionmunicipale.shared.validation.ModePaiement;
import sn.kafountine.gestionmunicipale.shared.validation.Montant;
import sn.kafountine.gestionmunicipale.shared.validation.ValeurParmi;

/**
 * Corps de PUT /api/v1/urbanisme/{id}. Le demandeur ne change pas (pas de contribuableId). Un champ absent garde sa
 * valeur ; « » efface la description, la localisation ou la nature. Trancher (VALIDE, REJETE) est réservé au
 * régisseur : règle du service.
 */
public record DossierModification(
    @Size(max = 120, message = TROP_LONG) String type,
    @Size(max = 500, message = TROP_LONG) String description,
    @Montant(message = "Valeur positive ou nulle requise") Double surface,
    @Size(max = 255, message = TROP_LONG) String localisation,
    @Size(max = 120, message = TROP_LONG) String nature,
    @Montant(message = "Valeur positive ou nulle requise") Double montant,
    @ValeurParmi({"EN_ATTENTE", "VALIDE", "REJETE"}) String statut,
    @Annee Integer year,
    @ModePaiement String modePaiement) {

  public DossierModification {
    type = rogne(type);
    description = rogne(description);
    localisation = rogne(localisation);
    nature = rogne(nature);
  }

  UrbanismeService.Input versEntree() {
    return new UrbanismeService.Input(null, type, description, surface, localisation, nature, montant, statut,
        description != null, localisation != null, nature != null, modePaiement);
  }
}
