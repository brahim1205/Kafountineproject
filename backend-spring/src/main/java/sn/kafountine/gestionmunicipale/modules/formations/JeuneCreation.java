package sn.kafountine.gestionmunicipale.modules.formations;

import static sn.kafountine.gestionmunicipale.shared.validation.Saisie.TROP_LONG;
import static sn.kafountine.gestionmunicipale.shared.validation.Saisie.rogne;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import sn.kafountine.gestionmunicipale.shared.validation.Annee;
import sn.kafountine.gestionmunicipale.shared.validation.DateLisible;
import sn.kafountine.gestionmunicipale.shared.validation.NumeroTelephone;
import sn.kafountine.gestionmunicipale.shared.validation.PieceIdentite;
import sn.kafountine.gestionmunicipale.shared.validation.ValeurParmi;

/** Corps de POST /api/v1/jeunes : un jeune inscrit au programme de formation. */
public record JeuneCreation(
    @NotBlank(message = "Nom requis") @Size(max = 100, message = "Nom requis (max 100)") String nom,
    @NotBlank(message = "Prénom requis") @Size(max = 100, message = "Prénom requis (max 100)") String prenom,
    @NotBlank(message = "CNI requis") @Size(max = 50, message = "CNI requis (max 50)") @PieceIdentite String cni,
    @NotBlank(message = "Téléphone requis") @Size(max = 20, message = "Téléphone requis (max 20)") @NumeroTelephone String telephone,
    @Size(max = 255, message = TROP_LONG) String adresse,
    @Size(max = 120, message = TROP_LONG) String niveauEtude,
    @NotNull(message = "Option invalide : une valeur parmi \"M\"|\"F\"|\"AUTRE\" attendue") @ValeurParmi({"M", "F", "AUTRE"}) String sexe,
    @NotBlank(message = "Date invalide") @Size(max = 50, message = "Date invalide (max 50)") @DateLisible String dateNaiss,
    @Size(max = 255, message = TROP_LONG) String photo,
    @Annee Integer year) {

  public JeuneCreation {
    nom = rogne(nom);
    prenom = rogne(prenom);
    cni = rogne(cni);
    telephone = rogne(telephone);
    adresse = rogne(adresse);
    niveauEtude = rogne(niveauEtude);
    dateNaiss = rogne(dateNaiss);
    photo = rogne(photo);
  }

  FormationService.YouthInput versEntree() {
    return new FormationService.YouthInput(nom, prenom, cni, telephone, adresse, niveauEtude, sexe, dateNaiss, photo, year);
  }
}
