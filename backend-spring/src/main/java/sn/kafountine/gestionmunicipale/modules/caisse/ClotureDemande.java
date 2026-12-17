package sn.kafountine.gestionmunicipale.modules.caisse;

import static sn.kafountine.gestionmunicipale.shared.validation.Saisie.TROP_LONG;
import static sn.kafountine.gestionmunicipale.shared.validation.Saisie.rogne;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import sn.kafountine.gestionmunicipale.shared.validation.Identifiant;
import sn.kafountine.gestionmunicipale.shared.validation.Montant;

/**
 * Corps de POST /api/v1/caisse/clotures : montant compté en fin de journée. Sans date, aujourd'hui ; sans agentId,
 * la caisse de celui qui clôture. Un écart doit être expliqué dans les observations (règle du service).
 */
public record ClotureDemande(
    @Size(max = 10, message = TROP_LONG) String date,
    @Identifiant String agentId,
    @NotNull(message = "Le montant compté doit être positif") @Montant(message = "Le montant compté doit être positif") Double montantCompte,
    @Size(max = 500, message = TROP_LONG) String observations) {

  public ClotureDemande {
    date = rogne(date);
    observations = rogne(observations);
  }
}
