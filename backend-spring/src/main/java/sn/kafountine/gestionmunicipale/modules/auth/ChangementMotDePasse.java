package sn.kafountine.gestionmunicipale.modules.auth;

import static sn.kafountine.gestionmunicipale.shared.validation.Saisie.rogne;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Corps de POST /api/v1/auth/change-password. Ici seulement la longueur ; la force du nouveau mot de passe
 * (majuscule, chiffre, caractère spécial) est une règle du service ({@code PasswordPolicy}).
 */
public record ChangementMotDePasse(
    @NotNull(message = "Mot de passe actuel requis") @Size(min = 1, message = "Mot de passe actuel requis")
    @Size(max = 128, message = "Mot de passe actuel requis (max 128)") String currentPassword,
    @NotNull(message = ChangementMotDePasse.TROP_COURT) @Size(min = 12, message = ChangementMotDePasse.TROP_COURT)
    @Size(max = 128, message = ChangementMotDePasse.TROP_COURT + " (max 128)") String newPassword) {

  static final String TROP_COURT = "Le nouveau mot de passe doit contenir au moins 12 caractères";

  public ChangementMotDePasse {
    currentPassword = rogne(currentPassword);
    newPassword = rogne(newPassword);
  }
}
