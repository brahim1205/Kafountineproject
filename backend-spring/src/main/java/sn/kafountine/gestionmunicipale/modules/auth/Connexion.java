package sn.kafountine.gestionmunicipale.modules.auth;

import static sn.kafountine.gestionmunicipale.shared.validation.Saisie.rogne;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.Locale;
import sn.kafountine.gestionmunicipale.shared.validation.Motifs;

/**
 * Corps de POST /api/v1/auth/login. Lu par le contrôleur après les limites anti force brute (voir
 * {@code LectureCorps}). L'email est mis en minuscules : un compte se retrouve quelle que soit la casse saisie.
 */
public record Connexion(
    @NotNull(message = "Email invalide") @Size(min = 5, message = "Email invalide") @Size(max = 254, message = "Email invalide (max 254)")
    @Pattern(regexp = Motifs.EMAIL, message = "Email invalide") String email,
    @NotNull(message = "Mot de passe invalide") @Size(min = 8, message = "Mot de passe invalide")
    @Size(max = 128, message = "Mot de passe invalide (max 128)") String password) {

  public Connexion {
    email = email == null ? null : email.strip().toLowerCase(Locale.ROOT);
    password = rogne(password);
  }
}
