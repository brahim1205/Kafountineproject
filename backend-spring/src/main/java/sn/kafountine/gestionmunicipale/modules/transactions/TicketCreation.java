package sn.kafountine.gestionmunicipale.modules.transactions;

import static sn.kafountine.gestionmunicipale.shared.validation.Saisie.TROP_LONG;
import static sn.kafountine.gestionmunicipale.shared.validation.Saisie.rogne;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import sn.kafountine.gestionmunicipale.shared.validation.Identifiant;
import sn.kafountine.gestionmunicipale.shared.validation.ModePaiement;
import sn.kafountine.gestionmunicipale.shared.validation.Montant;
import sn.kafountine.gestionmunicipale.shared.validation.ValeurParmi;

/** Corps de POST /api/v1/transactions : ticket au guichet. Le montant est recalculé par le service sur l'arrêté. */
public record TicketCreation(
    @NotNull(message = "ID contribuable invalide") @Identifiant(message = "ID contribuable invalide") String contribuableId,
    @Size(max = 100, message = TROP_LONG) String categorie,
    @NotBlank(message = "Type de transaction requis") @Size(max = 100, message = "Type de transaction requis (max 100)") String type,
    @Size(max = 120, message = TROP_LONG) String service,
    @Min(value = 1, message = "Trop petit : nombre doit être >=1") Integer quantite,
    @NotNull(message = "Le montant doit être positif") @Montant(message = "Le montant doit être positif") Double montant,
    @ModePaiement String modePaiement,
    @ValeurParmi({"PAYE", "EN_ATTENTE", "ANNULE"}) String statut,
    @Size(max = 50, message = TROP_LONG) String date,
    // Accepté pour compatibilité avec le front ; le numéro de reçu est attribué par le serveur.
    @Size(max = 120, message = TROP_LONG) String reference) {

  public TicketCreation {
    categorie = rogne(categorie);
    type = rogne(type);
    service = rogne(service);
    date = rogne(date);
    reference = rogne(reference);
  }

  /** Sans précision : une unité, payée en espèces. */
  EnregistrementTicket.CreateInput versEntree(String agentId) {
    return new EnregistrementTicket.CreateInput(contribuableId, agentId, categorie, type, service, quantite == null ? 1 : quantite, montant,
        modePaiement == null ? "ESPECE" : modePaiement, statut == null ? "PAYE" : statut, date);
  }
}
