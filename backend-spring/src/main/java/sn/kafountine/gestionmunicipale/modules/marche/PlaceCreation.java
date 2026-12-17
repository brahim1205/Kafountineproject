package sn.kafountine.gestionmunicipale.modules.marche;

import static sn.kafountine.gestionmunicipale.shared.validation.Saisie.TROP_LONG;
import static sn.kafountine.gestionmunicipale.shared.validation.Saisie.rogne;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import sn.kafountine.gestionmunicipale.shared.validation.Annee;
import sn.kafountine.gestionmunicipale.shared.validation.AuMoinsUn;
import sn.kafountine.gestionmunicipale.shared.validation.Identifiant;
import sn.kafountine.gestionmunicipale.shared.validation.Montant;
import sn.kafountine.gestionmunicipale.shared.validation.ValeurParmi;

/**
 * Corps de POST /api/v1/marche/places. Le numéro arrive en « numeroPlace » ou, pour les anciens écrans, en
 * « numero » : l'un des deux suffit. Le téléphone est accepté mais pas enregistré (c'est celui de l'occupant).
 */
@AuMoinsUn(champs = {"numeroPlace", "numero"}, message = "Le numéro de place est requis")
public record PlaceCreation(
    @Size(min = 1, max = 50, message = "Numéro requis") String numeroPlace,
    @Size(min = 1, max = 50, message = "Numéro requis") String numero,
    @NotBlank(message = "Type requis") @Size(max = 80, message = "Type requis (max 80)") String type,
    @NotBlank(message = "Zone requise") @Size(max = 80, message = "Zone requise (max 80)") String zone,
    @Identifiant String occupantId,
    @Size(max = 120, message = TROP_LONG) String activite,
    @Size(max = 20, message = TROP_LONG) String telephone,
    @NotNull(message = PlaceCreation.POSITIF) @Montant(message = PlaceCreation.POSITIF) Double tarif,
    @Size(max = 40, message = TROP_LONG) String periode,
    @ValeurParmi({"LIBRE", "OCCUPEE", "DISPONIBLE"}) String statut,
    @Annee Integer year) {

  static final String POSITIF = "Valeur positive ou nulle requise";

  public PlaceCreation {
    numeroPlace = rogne(numeroPlace);
    numero = rogne(numero);
    type = rogne(type);
    zone = rogne(zone);
    activite = rogne(activite);
    telephone = rogne(telephone);
    periode = rogne(periode);
  }

  MarcheService.PlaceInput versEntree() {
    return new MarcheService.PlaceInput(numeroPlace, numero, type, zone, occupantId, occupantId != null, activite, activite != null,
        tarif, periode, statut, year);
  }
}
