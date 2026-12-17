package sn.kafountine.gestionmunicipale.modules.transactions;

import static sn.kafountine.gestionmunicipale.shared.validation.Saisie.TROP_LONG;
import static sn.kafountine.gestionmunicipale.shared.validation.Saisie.rogne;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import sn.kafountine.gestionmunicipale.shared.validation.Identifiant;
import sn.kafountine.gestionmunicipale.shared.validation.ModePaiement;
import sn.kafountine.gestionmunicipale.shared.validation.Montant;
import sn.kafountine.gestionmunicipale.shared.validation.ValeurParmi;

/** Corps de PUT /api/v1/transactions/{id}. Un champ absent garde sa valeur. */
public record TicketModification(
    @Identifiant(message = "ID contribuable invalide") String contribuableId,
    @Size(max = 100, message = TROP_LONG) String type,
    @Size(max = 120, message = TROP_LONG) String service,
    @Min(value = 1, message = "Trop petit : nombre doit être >=1") Integer quantite,
    @Montant(message = "Le montant doit être positif") Double montant,
    @ModePaiement String modePaiement,
    @ValeurParmi({"PAYE", "EN_ATTENTE", "ANNULE"}) String statut) {

  public TicketModification {
    type = rogne(type);
    service = rogne(service);
  }

  TransactionService.UpdateInput versEntree() {
    return new TransactionService.UpdateInput(contribuableId, type, service, quantite, montant, modePaiement, statut);
  }
}
