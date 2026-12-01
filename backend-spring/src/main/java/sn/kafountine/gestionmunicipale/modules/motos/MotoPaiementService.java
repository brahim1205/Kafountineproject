package sn.kafountine.gestionmunicipale.modules.motos;

import java.time.Instant;
import java.time.Year;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.kafountine.gestionmunicipale.modules.caisse.CaisseService;
import sn.kafountine.gestionmunicipale.shared.audit.Actor;
import sn.kafountine.gestionmunicipale.shared.audit.AuditTrail;
import sn.kafountine.gestionmunicipale.shared.errors.AppException;
import sn.kafountine.gestionmunicipale.shared.numbering.NumeroSequence;
import sn.kafountine.gestionmunicipale.shared.persistence.Db;
import sn.kafountine.gestionmunicipale.shared.text.Js;
import sn.kafountine.gestionmunicipale.shared.validation.Common;

/** Paiements des motos : cotisations, amendes et droit d'adhésion, et leur annulation. */
@Service
public class MotoPaiementService {
  /** Colonnes de la moto recopiées dans la ligne d'un paiement pour l'afficher avec sa moto. */
  private static final List<String> COLONNES_MOTO = List.of("matricule", "marque", "modele", "annee", "couleur", "proprietaireId", "conducteurId",
      "permis", "photo", "montantPenalite", "proprietaireNom", "proprietairePrenom", "proprietaireNin", "proprietaireTelephone",
      "conducteurNom", "conducteurPrenom", "conducteurNin", "conducteurTelephone");

  public record Configuration(double droitAdhesion, double tarifMensuel, double penaliteRetard, double amendePolice) {}

  public record PaymentInput(String motoId, String type, String reference, String mois, Integer year, String modePaiement) {}

  private final MotoRepository motos;
  private final AuditTrail auditTrail;
  private final NumeroSequence numeros;
  private final CaisseService caisse;

  public MotoPaiementService(MotoRepository motos, AuditTrail auditTrail, NumeroSequence numeros, CaisseService caisse) {
    this.motos = motos;
    this.auditTrail = auditTrail;
    this.numeros = numeros;
    this.caisse = caisse;
  }

  public Configuration configuration() {
    return new Configuration(MotoReglement.DROIT_ADHESION, MotoReglement.TARIF_MENSUEL, MotoReglement.PENALITE_RETARD, MotoReglement.AMENDE_POLICE);
  }

  public long countPayments(int year) {
    return motos.compterPaiements(year);
  }

  public List<MotoVues.Paiement> listPayments(int year, Common.Paging paging) {
    List<Map<String, Object>> rows = paging == null ? motos.paiements(year, null, null) : motos.paiements(year, paging.limit(), paging.offset());
    Instant now = Instant.now();
    List<MotoVues.Paiement> result = new ArrayList<>();
    for (Map<String, Object> row : rows) result.add(MotoVues.paiement(row, now));
    return result;
  }

  @Transactional
  public MotoVues.Paiement createPayment(Actor actor, PaymentInput input) {
    String actorName = auditTrail.displayName(actor.userId());
    String motoId = input.motoId() == null ? "" : input.motoId().strip();
    if (motoId.isEmpty()) throw AppException.validation("La moto est requise pour enregistrer un paiement.");
    caisse.assertOuverte(actor.userId(), Instant.now());
    // Deux encaissements simultanés sur la même moto s'exécutent l'un après l'autre.
    motos.verrouiller(motoId);
    Map<String, Object> moto = motos.parId(motoId);
    if (moto == null || MotoService.SUPPRIMEE.equals(moto.get("statut"))) throw AppException.notFound("Moto introuvable.");
    String type = input.type() != null && !input.type().isEmpty() ? input.type() : "COTISATION";
    boolean cotisation = type.equals("COTISATION");
    Instant paiementDate = Instant.now().truncatedTo(ChronoUnit.MILLIS);
    Instant echeance = Db.date(moto, "prochainPaiement");
    // Montant fixé par le règlement : jamais fourni par le navigateur.
    double montant = MotoReglement.montantPaiement(cotisation,
        MotoReglement.estEnRetard(Boolean.TRUE.equals(moto.get("enRetard")), echeance, paiementDate));
    int year = input.year() != null && input.year() != 0 ? input.year() : Year.now().getValue();
    // Le numéro du reçu officiel est attribué ici, jamais par le navigateur.
    String numeroRecu = numeros.next(NumeroSequence.Series.RECU_MOTO, year);
    String mois = input.mois() != null && !input.mois().isEmpty() ? input.mois().strip()
        : cotisation && echeance != null ? MotoReglement.moisCouvert(echeance) : MotoReglement.libelleMois(paiementDate.atZone(ZoneOffset.UTC).toLocalDate());
    Map<String, Object> row = encaisser(moto, type, montant, input.reference() != null && !input.reference().isEmpty() ? input.reference().strip() : null,
        paiementDate, mois, numeroRecu, actorName, year, cotisation ? MotoReglement.limiteApres(echeance != null ? echeance : paiementDate) : echeance,
        actor.userId(), input.modePaiement());
    auditTrail.record(actor, "Paiement moto", "Motos", (cotisation ? "Paiement enregistré" : "Amende police enregistrée") + " pour la moto "
        + moto.get("matricule") + " (" + Js.num(montant) + " FCFA)");
    return MotoVues.paiement(row, Instant.now());
  }

  /**
   * Enregistre un paiement encaissé et renvoie sa ligne complétée par la moto. Seule la cotisation fait
   * avancer l'échéance : adhésion et amende sont des paiements à part.
   */
  Map<String, Object> encaisser(Map<String, Object> moto, String type, double montant, String reference, Instant paiementDate, String mois,
      String numeroRecu, String agent, int year, Instant nextDue, String agentId, String modePaiement) {
    boolean cotisation = type.equals("COTISATION");
    String motoId = Db.str(moto, "id");
    Map<String, Object> row = motos.insererPaiement(new MotoRepository.Paiement(motoId, type, montant, reference, paiementDate, mois, numeroRecu,
        agent, year, agentId, modePaiement == null ? "ESPECE" : modePaiement));
    for (String key : COLONNES_MOTO) row.put(key, moto.get(key));
    row.put("motoStatut", moto.get("statut"));
    row.put("enRetard", cotisation ? Boolean.FALSE : moto.get("enRetard"));
    row.put("prochainPaiement", nextDue);
    row.put("dernierPaiement", cotisation ? paiementDate : moto.get("dernierPaiement"));
    if (cotisation) motos.avancerEcheance(motoId, paiementDate, nextDue);
    return row;
  }

  @Transactional
  public void cancelPayment(Actor actor, String id, String motif) {
    Map<String, Object> payment = motos.verrouillerPaiement(id);
    if (payment == null) throw AppException.notFound("Paiement introuvable.");
    if ("ANNULE".equals(payment.get("statut"))) throw AppException.conflict("Ce paiement est déjà annulé.");
    Common.assertRecordYearOpen((int) Db.num(payment, "year"));
    caisse.assertOuverte(Db.str(payment, "agentId"), Db.date(payment, "datePaiement"));
    String motoId = Db.str(payment, "motoId");
    Map<String, Object> moto = motos.verrouiller(motoId);
    if ("COTISATION".equals(payment.get("type"))) {
      List<Map<String, Object>> cotisations = motos.deuxDernieresCotisations(motoId);
      if (!id.equals(Db.str(cotisations.get(0), "id"))) throw AppException.conflict("Annulez d'abord la cotisation la plus récente de cette moto.");
      motos.reculerEcheance(motoId, MotoReglement.limiteAvant(Db.date(moto, "prochainPaiement")),
          cotisations.size() > 1 ? cotisations.get(1).get("datePaiement") : null);
    }
    motos.annulerPaiement(id);
    auditTrail.record(actor, "Annulation paiement moto", "Motos", "Paiement " + (payment.get("numeroRecu") == null ? id : payment.get("numeroRecu"))
        + " de la moto " + moto.get("matricule") + " annulé (" + Js.num(Db.num(payment, "montant")) + " FCFA) : " + motif, "warning");
  }
}
