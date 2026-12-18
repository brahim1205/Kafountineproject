package sn.kafountine.gestionmunicipale.modules.marche;

import static sn.kafountine.gestionmunicipale.shared.validation.Saisie.TROP_LONG;
import static sn.kafountine.gestionmunicipale.shared.validation.Saisie.rogne;

import jakarta.validation.constraints.Size;
import sn.kafountine.gestionmunicipale.shared.validation.Annee;
import sn.kafountine.gestionmunicipale.shared.validation.Identifiant;
import sn.kafountine.gestionmunicipale.shared.validation.Montant;
import sn.kafountine.gestionmunicipale.shared.validation.ValeurParmi;

/**
 * Corps de PUT /api/v1/marche/places/{id}. Un champ absent garde sa valeur. L'occupant : un identifiant le change,
 * {@code null} libère la place (lu dans le corps brut par le contrôleur), « » ou absent le laisse inchangé.
 */
public record PlaceModification(
    @Size(max = 50, message = TROP_LONG) String numeroPlace,
    @Size(max = 80, message = TROP_LONG) String type,
    @Size(max = 80, message = TROP_LONG) String zone,
    @Identifiant String occupantId,
    @Size(max = 120, message = TROP_LONG) String activite,
    @Size(max = 20, message = TROP_LONG) String telephone,
    @Montant(message = PlaceCreation.POSITIF) Double tarif,
    @Size(max = 40, message = TROP_LONG) String periode,
    @ValeurParmi({"LIBRE", "OCCUPEE", "DISPONIBLE"}) String statut,
    @Annee Integer year) {

  public PlaceModification {
    numeroPlace = rogne(numeroPlace);
    type = rogne(type);
    zone = rogne(zone);
    // « » : occupant inchangé, comme un champ absent. L'identifiant n'est pas rogné : « id » entouré d'espaces est refusé.
    if (occupantId != null && occupantId.isEmpty()) occupantId = null;
    activite = rogne(activite);
    telephone = rogne(telephone);
    periode = rogne(periode);
  }

  /** {@code occupantNul} : le corps contient « "occupantId": null », la place est libérée. */
  MarcheService.PlaceInput versEntree(boolean occupantNul) {
    return new MarcheService.PlaceInput(numeroPlace, null, type, zone, occupantId, occupantId != null || occupantNul, activite,
        activite != null, tarif, periode, statut, year);
  }
}
