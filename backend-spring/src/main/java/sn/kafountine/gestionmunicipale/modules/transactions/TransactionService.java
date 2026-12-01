package sn.kafountine.gestionmunicipale.modules.transactions;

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
import sn.kafountine.gestionmunicipale.modules.caisse.CaisseService;
import sn.kafountine.gestionmunicipale.shared.audit.Actor;
import sn.kafountine.gestionmunicipale.shared.audit.AuditTrail;
import sn.kafountine.gestionmunicipale.shared.config.JacksonConfig;
import sn.kafountine.gestionmunicipale.shared.errors.AppException;
import sn.kafountine.gestionmunicipale.shared.http.Api;
import sn.kafountine.gestionmunicipale.shared.numbering.NumeroSequence;
import sn.kafountine.gestionmunicipale.shared.persistence.Db;
import sn.kafountine.gestionmunicipale.shared.text.Js;
import sn.kafountine.gestionmunicipale.shared.validation.Common;
import sn.kafountine.gestionmunicipale.shared.validation.Input;

/** Règles métier des tickets de recettes ; l'accès SQL est dans {@link TransactionRepository}. */
@Service
public class TransactionService {
  private static final Pattern CSV_SPECIAL = Pattern.compile("[\",\r\n]");
  private static final List<String> HEADER = List.of("Numéro", "Date", "Heure", "Catégorie", "Service", "Contribuable", "NIN", "Agent", "Montant", "Statut", "Mode de paiement");
  private static final int TAILLE_LOT_EXPORT = 2000;

  private final TransactionRepository tickets;
  private final TaxCatalog catalog;
  private final CategoryLabels labels;
  private final NumeroSequence numeros;
  private final AuditTrail auditTrail;
  private final CaisseService caisse;

  public TransactionService(TransactionRepository tickets, TaxCatalog catalog, CategoryLabels labels, NumeroSequence numeros, AuditTrail auditTrail,
      CaisseService caisse) {
    this.tickets = tickets;
    this.catalog = catalog;
    this.labels = labels;
    this.numeros = numeros;
    this.auditTrail = auditTrail;
    this.caisse = caisse;
  }

  public List<Map<String, Object>> categories() {
    return catalog.listCategories();
  }

  public List<Map<String, Object>> categoryServices(String id) {
    return catalog.listServices(id);
  }

  /** Étend la catégorie demandée à toutes les valeurs stockées qui portent le même libellé. */
  private TransactionCriteria withCategoryVariants(TransactionCriteria criteria) {
    if (criteria.categorie() == null || criteria.categorie().isEmpty()) return criteria;
    UnaryOperator<String> label = labels.labeler();
    String target = label.apply(criteria.categorie());
    Set<String> categories = new LinkedHashSet<>();
    categories.add(criteria.categorie());
    for (Map<String, Object> row : tickets.compteParCategorie(criteria.year())) {
      String value = Db.str(row, "categorie");
      if (label.apply(value).equals(target)) categories.add(value);
    }
    return criteria.withCategories(new ArrayList<>(categories));
  }

  // --- Lecture -----------------------------------------------------------------------------------

  private static Map<String, Object> contribuableJson(Map<String, Object> row) {
    if (row == null) return null;
    Map<String, Object> copy = new LinkedHashMap<>(row);
    copy.put("montantImpot", Js.decimal(row.get("montantImpot")));
    return copy;
  }

  private static Set<String> ids(List<Map<String, Object>> rows, String key) {
    Set<String> ids = new LinkedHashSet<>();
    for (Map<String, Object> row : rows) ids.add(Db.str(row, key));
    return ids;
  }

  public Map<String, Object> list(TransactionCriteria input, int page, int limit) {
    TransactionCriteria criteria = withCategoryVariants(input);
    List<Map<String, Object>> rows = tickets.page(criteria, limit, (long) (page - 1) * limit);
    long total = tickets.compter(criteria);
    TransactionRepository.Totaux paid = tickets.totauxPayes(criteria);

    Map<String, Map<String, Object>> contribuables = tickets.contribuablesParId(ids(rows, "contribuableId"));
    Map<String, Map<String, Object>> agents = tickets.agentsParId(ids(rows, "agentId"));
    List<Map<String, Object>> data = new ArrayList<>();
    for (Map<String, Object> row : rows) {
      Map<String, Object> item = new LinkedHashMap<>(row);
      item.put("contribuable", contribuableJson(contribuables.get(Db.str(row, "contribuableId"))));
      item.put("agent", agents.get(Db.str(row, "agentId")));
      data.add(item);
    }
    Map<String, Object> meta = Api.map("page", page, "limit", limit, "total", total,
        "totalPages", Math.max(1, (long) Math.ceil((double) total / limit)),
        "montantPaye", paid.montant(), "nombrePaye", paid.nombre());
    return Api.map("data", data, "meta", meta);
  }

  public List<Map<String, Object>> usedCategories(int year) {
    UnaryOperator<String> label = labels.labeler();
    Map<String, Map<String, Object>> byLabel = new LinkedHashMap<>();
    for (Map<String, Object> row : tickets.compteParCategorie(year)) {
      String libelle = label.apply(Db.str(row, "categorie"));
      Map<String, Object> current = byLabel.get(libelle);
      byLabel.put(libelle, Api.map("valeur", current != null ? current.get("valeur") : row.get("categorie"), "libelle", libelle,
          "nombre", (current != null ? (long) current.get("nombre") : 0L) + (long) Db.num(row, "nombre")));
    }
    Collator collator = Collator.getInstance(Locale.FRENCH);
    List<Map<String, Object>> result = new ArrayList<>(byLabel.values());
    result.sort((a, b) -> collator.compare((String) a.get("libelle"), (String) b.get("libelle")));
    return result;
  }

  /** Recettes encaissées (PAYE) d'une période, réparties par catégorie (periodStats). */
  private Map<String, Object> periodStats(List<Map<String, Object>> rows, UnaryOperator<String> label) {
    Map<String, Double> byCategory = new LinkedHashMap<>();
    double total = 0;
    long transactions = 0;
    for (Map<String, Object> row : rows) {
      String nom = label.apply(Db.str(row, "categorie"));
      double montant = Db.num(row, "montant");
      byCategory.merge(nom, montant, Double::sum);
      total += montant;
      transactions += (long) Db.num(row, "nombre");
    }
    final double sum = total;
    List<Map.Entry<String, Double>> entries = new ArrayList<>(byCategory.entrySet());
    entries.sort((a, b) -> Double.compare(b.getValue(), a.getValue()));
    List<Map<String, Object>> categories = new ArrayList<>();
    for (var entry : entries) {
      categories.add(Api.map("nom", entry.getKey(), "montant", entry.getValue(),
          "pourcentage", sum > 0 ? Math.round(entry.getValue() / sum * 100) : 0));
    }
    return Api.map("total", total, "transactions", transactions, "categories", categories);
  }

  public Map<String, Object> statistics(int year) {
    ZoneId zone = ZoneId.systemDefault();
    LocalDate today = LocalDate.now(zone);
    Instant startOfDay = today.atStartOfDay(zone).toInstant();
    Instant startOfNextDay = today.plusDays(1).atStartOfDay(zone).toInstant();
    Instant startOfMonth = today.withDayOfMonth(1).atStartOfDay(zone).toInstant();
    Instant startOfNextMonth = today.withDayOfMonth(1).plusMonths(1).atStartOfDay(zone).toInstant();
    UnaryOperator<String> label = labels.labeler();
    TransactionRepository.Totaux totals = tickets.totauxAnnee(year);
    Map<String, Object> annee = periodStats(tickets.payesParCategorie(year, null, null), label);
    return Api.map(
        "aujourdhui", periodStats(tickets.payesParCategorie(year, startOfDay, startOfNextDay), label),
        "mois", periodStats(tickets.payesParCategorie(year, startOfMonth, startOfNextMonth), label),
        "annee", annee,
        "totalTransactions", totals.nombre(),
        "recettesPayees", annee.get("total"),
        "recettesTotal", totals.montant());
  }

  // --- Export CSV --------------------------------------------------------------------------------

  private static String cell(Object value) {
    String text = value == null ? "" : value instanceof Double d ? Js.num(d) : value.toString();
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

  private static String person(Object prenom, Object nom) {
    return ((prenom == null ? "" : prenom) + " " + (nom == null ? "" : nom)).strip();
  }

  /** Export par lots de 2 000 (curseur createdAt, id), écrit au fil de l'eau. */
  public void export(TransactionCriteria input, Writer out) throws IOException {
    UnaryOperator<String> label = labels.labeler();
    out.write("﻿" + line(HEADER));
    TransactionCriteria criteria = withCategoryVariants(input);
    Instant cursorCreatedAt = null;
    String cursorId = null;
    for (;;) {
      List<Map<String, Object>> batch = tickets.lotExport(criteria, cursorCreatedAt, cursorId, TAILLE_LOT_EXPORT);
      if (batch.isEmpty()) return;
      StringBuilder chunk = new StringBuilder();
      for (Map<String, Object> row : batch) {
        String iso = JacksonConfig.iso(Db.date(row, "date"));
        chunk.append(line(List.of(Db.str(row, "numero"), iso.substring(0, 10), iso.substring(11, 16), label.apply(Db.str(row, "categorie")),
            Db.str(row, "service"), person(row.get("cPrenom"), row.get("cNom")), row.get("cNin") == null ? "" : row.get("cNin"),
            person(row.get("aPrenom"), row.get("aNom")), Db.num(row, "montant"), Db.str(row, "statut"), Db.str(row, "modePaiement"))));
      }
      out.write(chunk.toString());
      out.flush();
      if (batch.size() < TAILLE_LOT_EXPORT) return;
      Map<String, Object> last = batch.get(batch.size() - 1);
      cursorCreatedAt = Db.date(last, "createdAt");
      cursorId = Db.str(last, "id");
    }
  }

  // --- Écritures ---------------------------------------------------------------------------------

  /** Ligne Transaction telle que Prisma la rend après create/update : montants Decimal en chaîne. */
  private Map<String, Object> rawTransaction(String id) {
    Map<String, Object> row = tickets.ligne(id);
    row.put("tarifUnitaire", Js.decimal(row.get("tarifUnitaire")));
    row.put("montant", Js.decimal(row.get("montant")));
    return row;
  }

  public record CreateInput(String contribuableId, String agentId, String categorie, String type, String service, Integer quantite,
      Double montant, String modePaiement, String statut, String date) {}

  private static String firstNonEmpty(String... values) {
    for (String value : values) {
      if (value != null && !value.isEmpty()) return value;
    }
    return null;
  }

  /** Un service du catalogue est facturé à son tarif officiel, quel que soit le montant envoyé par le navigateur. */
  private Double montantReglementaire(String categorie, String service, int quantite) {
    for (Map<String, Object> item : catalog.listServices(categorie)) {
      if (service.equals(item.get("nom")) || service.equals(item.get("id"))) {
        return montantDuService(((Number) item.get("tarif")).doubleValue(), quantite, item.get("calcul"));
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
  static double montantDuService(double tarif, int quantite, Object calcul) {
    if ("pourcentage".equals(calcul)) return Math.round(tarif * quantite / 100.0);
    return tarif * quantite;
  }

  @Transactional
  public Map<String, Object> create(Actor actor, CreateInput input) {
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
      if (date == null) throw new IllegalArgumentException("Invalid value for argument `date`: Provided Date object is invalid.");
    } else {
      date = Instant.now();
    }
    String numero = numeros.next(NumeroSequence.Series.TRANSACTION, year);
    String id = Db.uuid();
    tickets.inserer(new TransactionRepository.Nouveau(id, numero, input.contribuableId(), input.agentId(), categorie, service, quantite, montant,
        firstNonEmpty(input.modePaiement(), "ESPECE"), firstNonEmpty(input.statut(), "PAYE"), date, year, Instant.now()));
    Map<String, Object> created = rawTransaction(id);
    auditTrail.record(actor, "Encaissement", "Recettes", "Transaction " + numero + " enregistrée : " + service + " (" + Js.num(montant) + " FCFA)");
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
  public Map<String, Object> update(Actor actor, String id, UpdateInput input) {
    TransactionRepository.Resume before = tickets.resume(id).orElseThrow(() -> AppException.notFound("Transaction introuvable."));
    assertModifiable(id);
    Map<String, Object> changes = new LinkedHashMap<>();
    if (input.contribuableId() != null) changes.put("contribuableId", input.contribuableId());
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
    Map<String, Object> updated = rawTransaction(id);
    String montant = montantFinal == null || montantFinal == before.montant() ? ""
        : " ; montant " + Js.num(before.montant()) + " → " + Js.num(montantFinal) + " FCFA";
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
        "Transaction " + existing.numero() + " annulée : " + existing.service() + " (" + Js.num(existing.montant()) + " FCFA)", "warning");
  }
}
