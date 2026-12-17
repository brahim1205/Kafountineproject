package sn.kafountine.gestionmunicipale.modules.utilisateurs;

import static sn.kafountine.gestionmunicipale.shared.validation.Saisie.TROP_LONG;
import static sn.kafountine.gestionmunicipale.shared.validation.Saisie.rogne;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.Locale;
import sn.kafountine.gestionmunicipale.shared.validation.Motifs;
import sn.kafountine.gestionmunicipale.shared.validation.NumeroTelephone;
import sn.kafountine.gestionmunicipale.shared.validation.ValeurParmi;

/** Corps de POST /api/v1/users (super administrateur). Textes rognés, email en minuscules, avant Bean Validation. */
public record UtilisateurCreation(
    @NotNull(message = "Email invalide") @Size(min = 5, message = "Email invalide") @Size(max = 254, message = "Email invalide (max 254)")
    @Pattern(regexp = Motifs.EMAIL, message = "Email invalide") String email,
    @NotBlank(message = "Nom requis") @Size(max = 100, message = "Nom requis (max 100)") String nom,
    @NotBlank(message = "Prénom requis") @Size(max = 100, message = "Prénom requis (max 100)") String prenom,
    @ValeurParmi({"ADMIN", "SUPER_ADMIN", "AGENT", "SERVICE_FINANCES", "QUAI_PECHE", "ETAT_CIVIL", "REGISSEUR"}) String role,
    // Facultatif ; « » vaut « pas de téléphone ».
    @Size(max = 20, message = TROP_LONG) @NumeroTelephone String telephone,
    @NotNull(message = "Mot de passe invalide") @Size(min = 12, message = "Mot de passe invalide")
    @Size(max = 128, message = "Mot de passe invalide (max 128)") String password) {

  public UtilisateurCreation {
    email = email == null ? null : email.strip().toLowerCase(Locale.ROOT);
    nom = rogne(nom);
    prenom = rogne(prenom);
    telephone = rogne(telephone);
    password = rogne(password);
  }

  UtilisateurService.UserInput versEntree() {
    return new UtilisateurService.UserInput(email, nom, prenom, role, telephone, telephone != null, password, null);
  }
}
