package sn.kafountine.gestionmunicipale.modules.diagnostic;

import static sn.kafountine.gestionmunicipale.shared.validation.Saisie.TROP_LONG;
import static sn.kafountine.gestionmunicipale.shared.validation.Saisie.rogne;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Corps de POST /api/v1/client-errors : erreur JavaScript remontée par le navigateur d'un agent. */
public record ErreurNavigateur(
    @NotBlank(message = "Message invalide") @Size(max = 1000, message = "Message invalide (max 1000)") String message,
    @Size(max = 8000, message = TROP_LONG) String stack,
    @Size(max = 500, message = TROP_LONG) String page) {

  public ErreurNavigateur {
    message = rogne(message);
    stack = rogne(stack);
    page = rogne(page);
  }
}
