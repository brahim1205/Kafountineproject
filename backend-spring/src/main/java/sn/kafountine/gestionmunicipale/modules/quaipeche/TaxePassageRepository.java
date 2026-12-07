package sn.kafountine.gestionmunicipale.modules.quaipeche;

/**
 * Ce que l'enregistrement de la taxe de passage demande à la base : l'expédition verrouillée, puis liée
 * au ticket émis. Implémentation : {@link JdbcQuaiPecheRepository}.
 */
public interface TaxePassageRepository {
  /** Verrouille l'expédition jusqu'à la fin de la transaction : la taxe n'est enregistrée qu'une fois. */
  void verrouillerExpedition(String id);

  QuaiPecheRepository.Expedition expedition(String id);

  boolean contribuableExiste(String id);

  void lierTicket(String expeditionId, String ticketId);
}
