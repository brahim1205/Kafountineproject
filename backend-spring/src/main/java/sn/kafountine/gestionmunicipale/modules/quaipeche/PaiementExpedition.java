package sn.kafountine.gestionmunicipale.modules.quaipeche;

import jakarta.validation.constraints.NotNull;
import sn.kafountine.gestionmunicipale.shared.validation.Identifiant;
import sn.kafountine.gestionmunicipale.shared.validation.ModePaiement;

/** Corps de POST /api/v1/quai-peche/expeditions/{id}/paiement : qui paie la taxe de passage, et comment (espèces par défaut). */
public record PaiementExpedition(
    @NotNull(message = PaiementExpedition.PAYEUR) @Identifiant(message = PaiementExpedition.PAYEUR) String contribuableId,
    @ModePaiement String modePaiement) {

  static final String PAYEUR = "Choisissez le payeur (contribuable).";
}
