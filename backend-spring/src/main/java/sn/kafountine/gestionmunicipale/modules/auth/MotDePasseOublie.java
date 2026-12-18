package sn.kafountine.gestionmunicipale.modules.auth;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.Locale;
import sn.kafountine.gestionmunicipale.shared.validation.Motifs;

/** Corps de POST /api/v1/auth/forgot-password. */
public record MotDePasseOublie(
    @NotNull(message = "Email invalide") @Size(min = 5, message = "Email invalide") @Size(max = 254, message = "Email invalide (max 254)")
    @Pattern(regexp = Motifs.EMAIL, message = "Email invalide") String email) {

  public MotDePasseOublie {
    email = email == null ? null : email.strip().toLowerCase(Locale.ROOT);
  }
}
