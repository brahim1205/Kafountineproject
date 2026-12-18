package sn.kafountine.gestionmunicipale.modules.auth;

import static sn.kafountine.gestionmunicipale.shared.validation.Saisie.TROP_LONG;
import static sn.kafountine.gestionmunicipale.shared.validation.Saisie.rogne;

import jakarta.validation.constraints.Size;

/** Corps de POST /api/v1/auth/refresh. Le jeton est facultatif : sans lui, celui du cookie est utilisé. */
public record Rafraichissement(@Size(max = 2048, message = TROP_LONG) String refreshToken) {

  public Rafraichissement {
    refreshToken = rogne(refreshToken);
  }
}
