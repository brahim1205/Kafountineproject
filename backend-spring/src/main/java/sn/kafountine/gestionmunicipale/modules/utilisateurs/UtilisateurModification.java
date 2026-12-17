package sn.kafountine.gestionmunicipale.modules.utilisateurs;

import static sn.kafountine.gestionmunicipale.shared.validation.Saisie.TROP_LONG;
import static sn.kafountine.gestionmunicipale.shared.validation.Saisie.rogne;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.Locale;
import sn.kafountine.gestionmunicipale.shared.validation.Motifs;
import sn.kafountine.gestionmunicipale.shared.validation.NumeroTelephone;
import sn.kafountine.gestionmunicipale.shared.validation.ValeurParmi;

/**
 * Corps de PUT /api/v1/users/{id}. Un champ absent (null) garde sa valeur ; un nom ou un prénom vide aussi. Un
 * téléphone « » efface le numéro. Le régisseur ne peut changer que le rôle : c'est au service de le vérifier.
 */
public record UtilisateurModification(
    @Size(min = 5, message = "Email invalide") @Size(max = 254, message = "Email invalide (max 254)")
    @Pattern(regexp = Motifs.EMAIL, message = "Email invalide") String email,
    @Size(max = 100, message = TROP_LONG) String nom,
    @Size(max = 100, message = TROP_LONG) String prenom,
    @ValeurParmi({"ADMIN", "SUPER_ADMIN", "AGENT", "SERVICE_FINANCES", "QUAI_PECHE", "ETAT_CIVIL", "REGISSEUR"}) String role,
    @Size(max = 20, message = TROP_LONG) @NumeroTelephone String telephone,
    @Size(min = 12, message = "Mot de passe invalide") @Size(max = 128, message = "Mot de passe invalide (max 128)") String password,
    Boolean isActive) {

  public UtilisateurModification {
    email = email == null ? null : email.strip().toLowerCase(Locale.ROOT);
    nom = rogne(nom);
    prenom = rogne(prenom);
    telephone = rogne(telephone);
    password = rogne(password);
  }

  UtilisateurService.UserInput versEntree() {
    return new UtilisateurService.UserInput(email, nom, prenom, role, telephone, telephone != null, password, isActive);
  }
}
