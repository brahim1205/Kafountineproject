package sn.kafountine.gestionmunicipale.modules.transactions;

import sn.kafountine.gestionmunicipale.shared.audit.Actor;

/**
 * Enregistrement d'un ticket de recette, au tarif officiel du catalogue. Utilisé par le guichet des taxes
 * et par les modules qui émettent un ticket (taxe de passage du quai de pêche). Implémentation :
 * {@link TransactionService}.
 */
public interface EnregistrementTicket {
  /** Champs d'un ticket à enregistrer ; un champ null prend sa valeur par défaut. */
  record CreateInput(String contribuableId, String agentId, String categorie, String type, String service, Integer quantite,
      Double montant, String modePaiement, String statut, String date) {}

  TransactionVues.Ticket create(Actor actor, CreateInput input);
}
