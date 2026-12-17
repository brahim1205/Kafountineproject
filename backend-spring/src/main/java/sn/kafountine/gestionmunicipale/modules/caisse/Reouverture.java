package sn.kafountine.gestionmunicipale.modules.caisse;

import static sn.kafountine.gestionmunicipale.shared.validation.Saisie.rogne;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Corps de POST /api/v1/caisse/clotures/{id}/rouvrir : le motif reste dans le journal d'audit. */
public record Reouverture(
    @NotNull(message = "Motif requis") @Size(min = 3, message = "Motif requis") @Size(max = 300, message = "Motif requis (max 300)") String motif) {

  public Reouverture {
    motif = rogne(motif);
  }
}
