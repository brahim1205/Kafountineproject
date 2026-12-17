package sn.kafountine.gestionmunicipale.modules.contribuables;

import static sn.kafountine.gestionmunicipale.shared.validation.Saisie.TROP_LONG;
import static sn.kafountine.gestionmunicipale.shared.validation.Saisie.rogne;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import sn.kafountine.gestionmunicipale.shared.validation.Motifs;
import sn.kafountine.gestionmunicipale.shared.validation.Montant;
import sn.kafountine.gestionmunicipale.shared.validation.NumeroTelephone;
import sn.kafountine.gestionmunicipale.shared.validation.PieceIdentite;

/**
 * Corps de POST /api/v1/contribuables. Les contraintes sont vérifiées par Bean Validation après le constructeur, qui
 * rogne les textes : « Diatta  » et « Diatta » sont la même saisie.
 */
public record ContribuableCreation(
    // Facultatif : tout le monde n'a pas de CNI (un enfant qui retire un extrait, par exemple).
    @Size(max = 30, message = TROP_LONG) @PieceIdentite String nin,
    @NotBlank(message = "Nom requis") @Size(max = 100, message = "Nom requis (max 100)") String nom,
    @NotBlank(message = "Prénom requis") @Size(max = 100, message = "Prénom requis (max 100)") String prenom,
    @NotBlank(message = "Date de naissance requise") @Size(max = 50, message = "Date de naissance requise (max 50)") String dateNaiss,
    @NotBlank(message = "Lieu de naissance requis") @Size(max = 100, message = "Lieu de naissance requis (max 100)") String lieuNaiss,
    @NotBlank(message = "Adresse requise") @Size(max = 255, message = "Adresse requise (max 255)") String adresse,
    @NotBlank(message = "Téléphone requis") @Size(max = 20, message = "Téléphone requis (max 20)") @NumeroTelephone String telephone,
    @Size(min = 5, max = 254, message = "Email invalide") @Pattern(regexp = Motifs.EMAIL, message = "Email invalide") String email,
    @Size(max = 100, message = TROP_LONG) String profession,
    @Pattern(regexp = ContribuableCreation.TYPES, message = ContribuableCreation.TYPE_INVALIDE) String typeContribuable,
    @Size(max = 100, message = TROP_LONG) String zone,
    @Montant Double montantImpot,
    Boolean isActive) {

  static final String TYPES = "PARTICULIER|ENTREPRISE|ASSOCIATION";
  static final String TYPE_INVALIDE = "Option invalide : une valeur parmi \"PARTICULIER\"|\"ENTREPRISE\"|\"ASSOCIATION\" attendue";

  public ContribuableCreation {
    nin = rogne(nin);
    nom = rogne(nom);
    prenom = rogne(prenom);
    dateNaiss = rogne(dateNaiss);
    lieuNaiss = rogne(lieuNaiss);
    adresse = rogne(adresse);
    telephone = rogne(telephone);
    // « » vaut « pas d'email ».
    email = email == null || email.isEmpty() ? null : email.strip();
    profession = rogne(profession);
    zone = rogne(zone);
  }

  /** Données pour le service ; un montant d'impôt nul vaut « non renseigné ». */
  ContribuableInput versEntree() {
    return new ContribuableInput(nin, nom, prenom, dateNaiss, lieuNaiss, adresse, telephone, email, profession, typeContribuable, zone,
        montantImpot == null || montantImpot == 0 ? null : montantImpot, isActive);
  }
}
