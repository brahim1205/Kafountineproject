package sn.kafountine.gestionmunicipale.modules.contribuables;

import static sn.kafountine.gestionmunicipale.shared.validation.Saisie.TROP_LONG;
import static sn.kafountine.gestionmunicipale.shared.validation.Saisie.rogne;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import sn.kafountine.gestionmunicipale.shared.validation.Motifs;
import sn.kafountine.gestionmunicipale.shared.validation.Montant;
import sn.kafountine.gestionmunicipale.shared.validation.NumeroTelephone;
import sn.kafountine.gestionmunicipale.shared.validation.PieceIdentite;
import sn.kafountine.gestionmunicipale.shared.validation.ValeurParmi;

/**
 * Corps de PUT /api/v1/contribuables/{id}. Un champ absent (null) garde sa valeur : d'où {@code @Size(min = 1)} et non
 * {@code @NotBlank}, qui refuserait l'absence. Un champ obligatoire de la fiche ne peut pas être vidé.
 */
public record ContribuableModification(
    // « » efface le NIN.
    @Size(max = 30, message = TROP_LONG) @PieceIdentite String nin,
    @Size(min = 1, message = "Nom requis") @Size(max = 100, message = "Nom requis (max 100)") String nom,
    @Size(min = 1, message = "Prénom requis") @Size(max = 100, message = "Prénom requis (max 100)") String prenom,
    @Size(max = 50, message = TROP_LONG) String dateNaiss,
    @Size(min = 1, message = "Lieu de naissance requis") @Size(max = 100, message = "Lieu de naissance requis (max 100)") String lieuNaiss,
    @Size(min = 1, message = "Adresse requise") @Size(max = 255, message = "Adresse requise (max 255)") String adresse,
    @Size(min = 1, message = "Téléphone requis") @Size(max = 20, message = "Téléphone requis (max 20)") @NumeroTelephone String telephone,
    @Size(min = 5, max = 254, message = "Email invalide") @Pattern(regexp = Motifs.EMAIL, message = "Email invalide") String email,
    @Size(max = 100, message = TROP_LONG) String profession,
    @ValeurParmi({"PARTICULIER", "ENTREPRISE", "ASSOCIATION"}) String typeContribuable,
    @Size(max = 100, message = TROP_LONG) String zone,
    @Montant Double montantImpot,
    Boolean isActive) {

  public ContribuableModification {
    nin = rogne(nin);
    nom = rogne(nom);
    prenom = rogne(prenom);
    dateNaiss = rogne(dateNaiss);
    lieuNaiss = rogne(lieuNaiss);
    adresse = rogne(adresse);
    telephone = rogne(telephone);
    // « » vaut « email inchangé ».
    email = email == null || email.isEmpty() ? null : email.strip();
    profession = rogne(profession);
    zone = rogne(zone);
  }

  ContribuableInput versEntree() {
    return new ContribuableInput(nin, nom, prenom, dateNaiss, lieuNaiss, adresse, telephone, email, profession, typeContribuable, zone,
        montantImpot, isActive);
  }
}
