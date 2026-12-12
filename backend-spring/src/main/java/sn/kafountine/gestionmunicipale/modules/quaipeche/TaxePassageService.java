package sn.kafountine.gestionmunicipale.modules.quaipeche;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.kafountine.gestionmunicipale.modules.transactions.TaxCatalog;
import sn.kafountine.gestionmunicipale.modules.transactions.EnregistrementTicket;
import sn.kafountine.gestionmunicipale.modules.transactions.TransactionVues;
import sn.kafountine.gestionmunicipale.shared.audit.Actor;
import sn.kafountine.gestionmunicipale.shared.audit.AuditTrail;
import sn.kafountine.gestionmunicipale.shared.errors.AppException;
import sn.kafountine.gestionmunicipale.shared.text.Formats;

/** Taxe de passage des camions frigorifiques (arrêté du 8 mai 2024, section VI), payée par ticket. */
@Service
public class TaxePassageService {
  /** Catégorie du catalogue qui porte la taxe des camions frigorifiques. */
  static final String CATEGORIE_CAMIONS = "stationnement-transport";

  private final TaxePassageRepository quai;
  private final TaxCatalog catalog;
  private final EnregistrementTicket transactions;
  private final AuditTrail auditTrail;

  public TaxePassageService(TaxePassageRepository quai, TaxCatalog catalog, EnregistrementTicket transactions, AuditTrail auditTrail) {
    this.quai = quai;
    this.catalog = catalog;
    this.transactions = transactions;
    this.auditTrail = auditTrail;
  }

  /**
   * Libellé du catalogue pour un passage de camion : vide ou chargé, puis la tranche de tonnage de la
   * capacité du camion (0 à 1 t, 1 à 10 t, 10 à 20 t, plus de 20 t). Sans capacité connue, le poids
   * chargé sert de référence.
   */
  static String tarifPassage(Double capaciteKg, double poidsKg) {
    boolean charge = poidsKg > 0;
    double reference = capaciteKg != null && capaciteKg > 0 ? capaciteKg : poidsKg;
    if (reference <= 0) {
      throw AppException.validation("Indiquez la capacité du camion (ou le poids chargé) pour calculer la taxe de passage.");
    }
    double tonnes = reference / 1000;
    String tranche = tonnes <= 1 ? "0-1 tonne" : tonnes <= 10 ? "1-10 tonnes" : tonnes <= 20 ? "10-20 tonnes" : "+20 tonnes";
    return "Camions frigorifiques " + (charge ? "charge" : "vide") + " - " + tranche;
  }

  private QuaiPecheRepository.Expedition expedition(String id) {
    QuaiPecheRepository.Expedition row = quai.expedition(id);
    if (row == null) throw AppException.notFound("Expédition introuvable.");
    return row;
  }

  /**
   * Enregistre la taxe de passage d'un camion : un ticket numéroté (reçu, mode de paiement, agent) au tarif
   * officiel, relié à l'expédition. Il compte ensuite dans les recettes, la caisse et les rapports comme
   * tout autre ticket, et ne s'annule qu'avec un motif. Une expédition ne paie qu'une fois.
   */
  @Transactional
  public QuaiPecheVues.Expedition enregistrer(Actor actor, String expeditionId, String contribuableId, String modePaiement) {
    quai.verrouillerExpedition(expeditionId);
    QuaiPecheRepository.Expedition expedition = expedition(expeditionId);
    QuaiPecheRepository.TicketTaxe dejaPaye = expedition.ticket();
    if (dejaPaye != null && "PAYE".equals(dejaPaye.statut())) {
      throw AppException.conflict("La taxe de passage de cette expédition est déjà enregistrée (ticket " + dejaPaye.numero() + ").");
    }
    if ("ANNULEE".equals(expedition.statut())) {
      throw AppException.validation("Une expédition annulée ne donne pas lieu à une taxe de passage.");
    }
    if (!quai.contribuableExiste(contribuableId)) {
      throw AppException.notFound("Contribuable introuvable.");
    }
    String service = tarifPassage(expedition.camion().capacite(), expedition.poids());
    double tarif = catalog.listServices(CATEGORIE_CAMIONS).stream()
        .filter(item -> service.equals(item.nom()))
        .mapToDouble(TaxCatalog.Service::tarif)
        .findFirst()
        .orElseThrow(() -> AppException.validation("Tarif introuvable dans le catalogue : « " + service + " ». Vérifiez les tarifs dans les paramètres."));
    TransactionVues.Ticket ticket = transactions.create(actor, new EnregistrementTicket.CreateInput(contribuableId, actor.userId(), CATEGORIE_CAMIONS,
        CATEGORIE_CAMIONS, service, 1, tarif, modePaiement, "PAYE", null));
    quai.lierTicket(expeditionId, ticket.id());
    auditTrail.record(actor, "Taxe de passage camion", "Quai de pêche", "Expédition " + expedition.numero() + " : ticket " + ticket.numero()
        + " (" + service + ", " + Formats.num(tarif) + " FCFA)", "success");
    return QuaiPecheVues.expedition(expedition(expeditionId));
  }
}
