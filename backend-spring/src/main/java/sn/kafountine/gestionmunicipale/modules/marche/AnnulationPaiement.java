package sn.kafountine.gestionmunicipale.modules.marche;

import static sn.kafountine.gestionmunicipale.shared.validation.Saisie.rogne;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Corps de POST /api/v1/marche/paiements/{id}/annuler : le motif reste dans le journal d'audit. */
public record AnnulationPaiement(
    @NotNull(message = "Motif requis") @Size(min = 3, message = "Motif requis") @Size(max = 300, message = "Motif requis (max 300)") String motif) {

  public AnnulationPaiement {
    motif = rogne(motif);
  }
}
