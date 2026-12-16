package sn.kafountine.gestionmunicipale.modules.transactions;

import static sn.kafountine.gestionmunicipale.shared.text.Texte.nomComplet;
import java.io.IOException;
import java.io.Writer;
import java.text.Collator;
import java.text.Normalizer;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Year;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.UnaryOperator;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.kafountine.gestionmunicipale.modules.caisse.CaisseOuverte;
import sn.kafountine.gestionmunicipale.modules.contribuables.Contribuable;
import sn.kafountine.gestionmunicipale.shared.audit.Actor;
import sn.kafountine.gestionmunicipale.shared.audit.AuditTrail;
import sn.kafountine.gestionmunicipale.shared.config.JacksonConfig;
import sn.kafountine.gestionmunicipale.shared.domain.ContribuableLookup;
import sn.kafountine.gestionmunicipale.shared.errors.AppException;
import sn.kafountine.gestionmunicipale.shared.http.Api;
import sn.kafountine.gestionmunicipale.shared.numbering.NumeroSequence;
import sn.kafountine.gestionmunicipale.shared.persistence.Db;
import sn.kafountine.gestionmunicipale.shared.text.Formats;
import sn.kafountine.gestionmunicipale.shared.validation.Common;
import sn.kafountine.gestionmunicipale.shared.validation.Input;

/** Règles métier des tickets de recettes ; l'accès SQL est dans {@link TransactionRepository}. */
@Service
public class TransactionService implements EnregistrementTicket {
  private static final Pattern CSV_SPECIAL = Pattern.compile("[\",\r\n]");
  private static final List<String> HEADER = List.of("Numéro", "Date", "Heure", "Catégorie", "Service", "Contribuable", "NIN", "Agent", "Montant", "Statut", "Mode de paiement");
  private static final int TAILLE_LOT_EXPORT = 2000;

  private final TransactionRepository tickets;
  private final TaxCatalog catalog;
  private final CategoryLabels labels;
  private final NumeroSequence numeros;
  private final AuditTrail auditTrail;
  private final CaisseOuverte caisse;
  private final ContribuableLookup contribuables;

  public TransactionService(TransactionRepository tickets, TaxCatalog catalog, CategoryLabels labels, NumeroSequence numeros, AuditTrail auditTrail,
      CaisseOuverte caisse, ContribuableLookup contribuables) {
    this.tickets = tickets;
    this.catalog = catalog;
    this.labels = labels;
    this.numeros = numeros;
    this.auditTrail = auditTrail;
    this.caisse = caisse;
    this.contribuables = contribuables;
  }

  public List<TaxCatalog.Categorie> categories() {
    return catalog.listCategories();
  }

  public List<TaxCatalog.Service> categoryServices(String id) {
    return catalog.listServices(id);
  }

  /** Étend la catégorie demandée à toutes les valeurs stockées qui portent le même libellé. */
  private TransactionCriteria withCategoryVariants(TransactionCriteria criteria) {
    if (criteria.categorie() == null || criteria.categorie().isEmpty()) return criteria;
    UnaryOperator<String> label = labels.labeler();
    String target = label.apply(criteria.categorie());
    Set<String> categories = new LinkedHashSet<>();
    categories.add(criteria.categorie());
    for (TransactionRepository.CompteCategorie row : tickets.compteParCategorie(criteria.year())) {
      String value = row.categorie();
      if (label.apply(value).equals(target)) categories.add(value);
    }
    return criteria.withCategories(new ArrayList<>(categories));
  }

  // --- Lecture -----------------------------------------------------------------------------------

  private static Set<String> ids(List<Ticket> rows, java.util.function.Function<Ticket, String> cle) {
    Set<String> ids = new LinkedHashSet<>();
    for (Ticket row : rows) ids.add(cle.apply(row));
    return ids;
  }

  public TransactionVues.PageTickets list(TransactionCriteria input, int page, int limit) {
    TransactionCriteria criteria = withCategoryVariants(input);
    List<Ticket> rows = tickets.page(criteria, limit, (long) (page - 1) * limit);
    long total = tickets.compter(criteria);
    TransactionRepository.Totaux paid = tickets.totauxPayes(criteria);

    Map<String, Contribuable> contribuables = tickets.contribuablesParId(ids(rows, Ticket::contribuableId));
    Map<String, TransactionRepository.Agent> agents = tickets.agentsParId(ids(rows, Ticket::agentId));
    List<TransactionVues.TicketDetaille> data = new ArrayList<>();
    for (Ticket row : rows) {
      data.add(TransactionVues.ticket(row, contribuables.get(row.contribuableId()), agents.get(row.agentId())));
    }
    Map<String, Object> meta = Api.map("page", page, "limit", limit, "total", total,
        "totalPages", Math.max(1, (long) Math.ceil((double) total / limit)),
        "montantPaye", paid.montant(), "nombrePaye", paid.nombre());
    return new TransactionVues.PageTickets(data, meta);
  }

  public List<TransactionVues.CategorieUtilisee> usedCategories(int year) {
    UnaryOperator<String> label = labels.labeler();
    Map<String, TransactionVues.CategorieUtilisee> byLabel = new LinkedHashMap<>();
    for (TransactionRepository.CompteCategorie row : tickets.compteParCategorie(year)) {
      String libelle = label.apply(row.categorie());
      TransactionVues.CategorieUtilisee current = byLabel.get(libelle);
      byLabel.put(libelle, new TransactionVues.CategorieUtilisee(current != null ? current.valeur() : row.categorie(), libelle,
          (current != null ? current.nombre() : 0L) + row.nombre()));
    }
    Collator collator = Collator.getInstance(Locale.FRENCH);
    List<TransactionVues.CategorieUtilisee> result = new ArrayList<>(byLabel.values());
    result.sort((a, b) -> collator.compare(a.libelle(), b.libelle()));
    return result;
  }

  /** Recettes encaissées (PAYE) d'une période, réparties par catégorie (periodStats). */
  private TransactionVues.Periode periodStats(List<TransactionRepository.RecetteCategorie> rows, UnaryOperator<String> label) {
    Map<String, Double> byCategory = new LinkedHashMap<>();
    double total = 0;
    long transactions = 0;
    for (TransactionRepository.RecetteCategorie row : rows) {
      String nom = label.apply(row.categorie());
      double montant = row.montant();
      byCategory.merge(nom, montant, Double::sum);
      total += montant;
      transactions += row.nombre();
    }
    final double sum = total;
    List<Map.Entry<String, Double>> entries = new ArrayList<>(byCategory.entrySet());
    entries.sort((a, b) -> Double.compare(b.getValue(), a.getValue()));
    List<TransactionVues.PartCategorie> categories = new ArrayList<>();
    for (var entry : entries) {
      categories.add(new TransactionVues.PartCategorie(entry.getKey(), entry.getValue(), sum > 0 ? Math.round(entry.getValue() / sum * 100) : 0));
    }
    return new TransactionVues.Periode(total, transactions, categories);
  }

  public TransactionVues.Statistiques statistics(int year) {
    ZoneId zone = ZoneId.systemDefault();
    LocalDate today = LocalDate.now(zone);
    Instant startOfDay = today.atStartOfDay(zone).toInstant();
    Instant startOfNextDay = today.plusDays(1).atStartOfDay(zone).toInstant();
    Instant startOfMonth = today.withDayOfMonth(1).atStartOfDay(zone).toInstant();
    Instant startOfNextMonth = today.withDayOfMonth(1).plusMonths(1).atStartOfDay(zone).toInstant();
    UnaryOperator<String> label = labels.labeler();
    TransactionRepository.Totaux totals = tickets.totauxAnnee(year);
    TransactionVues.Periode annee = periodStats(tickets.payesParCategorie(year, null, null), label);
    return new TransactionVues.Statistiques(periodStats(tickets.payesParCategorie(year, startOfDay, startOfNextDay), label),
        periodStats(tickets.payesParCategorie(year, startOfMonth, startOfNextMonth), label), annee, totals.nombre(), annee.total(), totals.montant());
  }

  // --- Export CSV --------------------------------------------------------------------------------

  private static String cell(Object value) {
    String text = value == null ? "" : value instanceof Double d ? Formats.num(d) : value.toString();
    return CSV_SPECIAL.matcher(text).find() ? "\"" + text.replace("\"", "\"\"") + "\"" : text;
  }

  private static String line(List<?> values) {
    StringBuilder sb = new StringBuilder();
    for (int i = 0; i < values.size(); i++) {
      if (i > 0) sb.append(',');
      sb.append(cell(values.get(i)));
    }
    return sb.append("\r\n").toString();
  }

  /** Export par lots de 2 000 (curseur createdAt, id), écrit au fil de l'eau. */
  public void export(TransactionCriteria input, Writer out) throws IOException {
    UnaryOperator<String> label = labels.labeler();
    out.write("﻿" + line(HEADER));
    TransactionCriteria criteria = withCategoryVariants(input);
    Instant cursorCreatedAt = null;
    String cursorId = null;
    for (;;) {
      List<TransactionRepository.LigneExport> batch = tickets.lotExport(criteria, cursorCreatedAt, cursorId, TAILLE_LOT_EXPORT);
      if (batch.isEmpty()) return;
      StringBuilder chunk = new StringBuilder();
      for (TransactionRepository.LigneExport row : batch) {
        String iso = JacksonConfig.iso(row.date());
        chunk.append(line(List.of(row.numero(), iso.substring(0, 10), iso.substring(11, 16), label.apply(row.categorie()), row.service(),
            nomComplet(row.contribuablePrenom(), row.contribuableNom()), row.contribuableNin() == null ? "" : row.contribuableNin(),
            nomComplet(row.agentPrenom(), row.agentNom()), row.montant(), row.statut(), row.modePaiement())));
      }
      out.write(chunk.toString());
      out.flush();
      if (batch.size() < TAILLE_LOT_EXPORT) return;
      TransactionRepository.LigneExport last = batch.get(batch.size() - 1);
      cursorCreatedAt = last.createdAt();
      cursorId = last.id();
    }
  }

  // --- Écritures ---------------------------------------------------------------------------------

  /** Ligne Transaction après écriture : montants Decimal en chaîne. */
  private TransactionVues.Ticket ticketEcrit(String id) {
    return TransactionVues.ticketEcrit(tickets.ligne(id));
  }

  private static String firstNonEmpty(String... values) {
    for (String value : values) {
      if (value != null && !value.isEmpty()) return value;
    }
    return null;
  }

  /** Un service du catalogue est facturé à son tarif officiel, quel que soit le montant envoyé par le navigateur. */
  private Double montantReglementaire(String categorie, String service, int quantite) {
    for (TaxCatalog.Service item : catalog.listServices(categorie)) {
      if (service.equals(item.nom()) || service.equals(item.id())) {
        return montantDuService(item.tarif(), quantite, item.calcul());
      }
    }
    return null;
  }

  /** Montant officiel d'une pénalité « Pénalité (type) » du barème, ou null si le service n'en est pas une. */
  private Double montantPenalite(String service) {
    if (service == null || !service.startsWith("Pénalité (") || !service.endsWith(")")) return null;
    String type = service.substring("Pénalité (".length(), service.length() - 1).strip();
    return tickets.montantPenalite(type).orElseThrow(() -> AppException.validation("Pénalité inconnue du barème : " + type + "."));
  }

  /**
   * Montant d'une ligne du catalogue : tarif × quantité, ou, pour un droit en pourcentage (15 % des recettes
   * d'une manifestation à entrée payante, arrêté du 8 mai 2024), taux × recettes déclarées, arrondi au franc.
   */
  static double montantDuService(double tarif, int quantite, String calcul) {
    if ("pourcentage".equals(calcul)) return Math.round(tarif * quantite / 100.0);
    return tarif * quantite;
  }

  /**
   * Droits que le compte Quai de pêche peut enregistrer lui-même (arrêté du 8 mai 2024). La taxe des camions
   * frigorifiques passe par l'expédition, pour rester reliée au passage du camion.
   */
  private static final Map<String, Set<String>> DROITS_QUAI = Map.of(
      "stationnement-transport", Set.of("Transport maritime - Pecheurs saisonniers", "Transport poisson - Moto chargeant poisson"),
      "marche", Set.of("Etals - Poissonnerie (etalage)"));

  static boolean droitQuai(String categorie, String service) {
    return categorie != null && service != null && DROITS_QUAI.getOrDefault(categorie, Set.of()).contains(service);
  }

  /**
   * Ticket saisi par un agent : le quai de pêche n'y enregistre que ses droits. Les tickets émis par un autre
   * module (taxe de passage) passent par {@link #create}, sans cette limite.
   */
  @Transactional
  public TransactionVues.Ticket creerAuGuichet(Actor actor, CreateInput input) {
    if ("QUAI_PECHE".equalsIgnoreCase(actor.role()) && !droitQuai(input.categorie(), input.service())) {
      throw AppException.forbidden("Le quai de pêche n'enregistre que ses droits : pêcheurs saisonniers, moto chargeant du poisson, poissonnerie.");
    }
    return create(actor, input);
  }

  private void assertContribuableExiste(String id) {
    if (contribuables.findById(id) == null) throw AppException.notFound("Contribuable introuvable.");
  }

  @Override
  @Transactional
  public TransactionVues.Ticket create(Actor actor, CreateInput input) {
    int year = Year.now().getValue();
    if ("PAYE".equals(input.statut())) caisse.assertOuverte(actor.userId(), Instant.now());
    String categorie = firstNonEmpty(input.categorie(), input.type(), "TAXE");
    String service = firstNonEmpty(input.service(), input.categorie(), input.type(), "Taxe");
    int quantite = input.quantite() == null || input.quantite() == 0 ? 1 : input.quantite();
    // Un acte s'enregistre comme demande d'état civil : un ticket en plus compterait deux fois la recette.
    if (acteEtatCivil(categorie)) {
      throw AppException.validation("Les actes d'état civil s'enregistrent depuis « Nouvelle demande », pas en ticket.");
    }
    boolean superAdmin = "SUPER_ADMIN".equalsIgnoreCase(actor.role());
    // Montant fixé par le serveur : tarif du catalogue, sinon barème des pénalités. Seul le super administrateur
    // peut enregistrer une recette hors catalogue (reprise, cas particulier), et elle reste tracée au journal.
    Double reglementaire = montantReglementaire(categorie, service, quantite);
    if (reglementaire == null && !superAdmin) reglementaire = montantPenalite(service);
    if (reglementaire == null && !superAdmin) {
      throw AppException.validation("Ce service ne figure pas au tarif officiel : « " + service + " ».");
    }
    double montant = reglementaire != null ? reglementaire : (input.montant() == null ? 0 : input.montant());
    Instant date;
    // Un ticket porte la date du jour : seule une reprise par le super administrateur peut être antidatée.
    if (superAdmin && input.date() != null && !input.date().isEmpty()) {
      date = Input.parseDate(input.date());
      if (date == null) throw AppException.validation("Date invalide.");
    } else {
      date = Instant.now();
    }
    assertContribuableExiste(input.contribuableId());
    String numero = numeros.next(NumeroSequence.Series.TRANSACTION, year);
    String id = Db.uuid();
    tickets.inserer(new TransactionRepository.Nouveau(id, numero, input.contribuableId(), input.agentId(), categorie, service, quantite, montant,
        firstNonEmpty(input.modePaiement(), "ESPECE"), firstNonEmpty(input.statut(), "PAYE"), date, year, Instant.now()));
    TransactionVues.Ticket created = ticketEcrit(id);
    auditTrail.record(actor, "Encaissement", "Recettes", "Transaction " + numero + " enregistrée : " + service + " (" + Formats.num(montant) + " FCFA)");
    return created;
  }

  public record UpdateInput(String contribuableId, String type, String service, Integer quantite, Double montant, String modePaiement, String statut) {}

  static boolean acteEtatCivil(String categorie) {
    String sansAccent = Normalizer.normalize(categorie == null ? "" : categorie, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
    return sansAccent.strip().toLowerCase(Locale.ROOT).replaceAll("[ _-]+", "-").startsWith("etat-civil");
  }

  /** Année close ou caisse clôturée : le ticket est arrêté. */
  private void assertModifiable(String id) {
    tickets.origine(id).ifPresent(origine -> {
      Common.assertRecordYearOpen(origine.year());
      caisse.assertOuverte(origine.agentId(), origine.createdAt());
    });
  }

  /**
   * Montant à enregistrer après une modification, ou null s'il ne change pas. Seul le super administrateur
   * saisit un montant libre. Pour les autres, un ticket délivré garde le montant de son reçu : il n'est
   * recalculé, au tarif officiel, que si le service ou la quantité changent, et ne se baisse jamais à la main.
   */
  private Double montantApresModification(Actor actor, String id, Map<String, Object> changes, UpdateInput input) {
    if ("SUPER_ADMIN".equalsIgnoreCase(actor.role())) return input.montant();
    TransactionRepository.Tarification actuel = tickets.tarification(id).orElseThrow(() -> AppException.notFound("Transaction introuvable."));
    String service = changes.containsKey("service") ? (String) changes.get("service") : actuel.service();
    int quantiteActuelle = Math.max(1, actuel.quantite());
    int quantite = input.quantite() != null ? input.quantite() : quantiteActuelle;
    boolean recalcul = !Objects.equals(service, actuel.service()) || quantite != quantiteActuelle;
    if (recalcul) {
      Double reglementaire = montantReglementaire(actuel.categorie(), service, quantite);
      if (reglementaire == null) reglementaire = montantPenalite(service);
      if (reglementaire == null) throw AppException.validation("Ce service ne figure pas au tarif officiel : « " + service + " ».");
      return reglementaire;
    }
    if (input.montant() != null && Math.abs(input.montant() - actuel.montant()) > 0.009) {
      throw AppException.forbidden("Le montant d'un ticket délivré est celui du reçu : seul le super administrateur peut le corriger.");
    }
    return null;
  }

  @Transactional
  public TransactionVues.Ticket update(Actor actor, String id, UpdateInput input) {
    TransactionRepository.Resume before = tickets.resume(id).orElseThrow(() -> AppException.notFound("Transaction introuvable."));
    assertModifiable(id);
    Map<String, Object> changes = new LinkedHashMap<>();
    if (input.contribuableId() != null) {
      assertContribuableExiste(input.contribuableId());
      changes.put("contribuableId", input.contribuableId());
    }
    // input.service || input.categorie || input.type (categorie n'est pas accepté par le schéma).
    if (input.type() != null) changes.put("service", input.service() != null && !input.service().isEmpty() ? input.service() : input.type());
    if (input.quantite() != null) changes.put("quantite", input.quantite());
    Double montantFinal = montantApresModification(actor, id, changes, input);
    if (montantFinal != null) {
      changes.put("montant", montantFinal);
      changes.put("tarifUnitaire", montantFinal);
    }
    if (input.modePaiement() != null) changes.put("modePaiement", input.modePaiement());
    // L'annulation passe par la suppression, qui la trace au journal ; une modification ne change pas le statut.
    if (input.statut() != null && !input.statut().equals(tickets.statut(id))) {
      throw AppException.validation("Le statut d'un ticket ne se modifie pas : utilisez l'annulation.");
    }
    if (tickets.modifier(id, changes, Instant.now()) == 0) {
      throw AppException.notFound("Ressource introuvable");
    }
    TransactionVues.Ticket updated = ticketEcrit(id);
    String montant = montantFinal == null || montantFinal == before.montant() ? ""
        : " ; montant " + Formats.num(before.montant()) + " → " + Formats.num(montantFinal) + " FCFA";
    auditTrail.record(actor, "Modification transaction", "Recettes", "Transaction " + before.numero() + " modifiée" + montant, "warning");
    return updated;
  }

  @Transactional
  public void delete(Actor actor, String id) {
    TransactionRepository.Resume existing = tickets.resume(id).orElseThrow(() -> AppException.notFound("Transaction introuvable."));
    assertModifiable(id);
    // Une recette n'est jamais effacée : elle est annulée et sort des totaux, sa trace reste.
    if (tickets.annuler(id) == 0) {
      throw AppException.conflict("Cette recette est déjà annulée.");
    }
    auditTrail.record(actor, "Annulation transaction", "Recettes",
        "Transaction " + existing.numero() + " annulée : " + existing.service() + " (" + Formats.num(existing.montant()) + " FCFA)", "warning");
  }
}
