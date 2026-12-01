package sn.kafountine.gestionmunicipale.modules.rapports;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import org.springframework.stereotype.Service;
import sn.kafountine.gestionmunicipale.shared.audit.Actor;
import sn.kafountine.gestionmunicipale.shared.audit.AuditTrail;
import sn.kafountine.gestionmunicipale.shared.config.JacksonConfig;
import sn.kafountine.gestionmunicipale.shared.errors.AppException;
import sn.kafountine.gestionmunicipale.shared.pdf.SimplePdf;
import sn.kafountine.gestionmunicipale.shared.text.Js;

/** Reçus et rapport annuel en PDF, journal consolidé (RapportService et PrismaLedgerSource côté Node). */
@Service
public class RapportService {
  public record Entry(String id, Instant date, String person, String type, double amount, String description, String module) {}

  public record Pdf(String filename, byte[] content) {}

  private static final DateTimeFormatter MONTH = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.FRENCH).withZone(ZoneId.systemDefault());
  private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd/MM/yyyy").withZone(ZoneId.systemDefault());

  private final RapportRepository lignes;
  private final AuditTrail auditTrail;

  public RapportService(RapportRepository lignes, AuditTrail auditTrail) {
    this.lignes = lignes;
    this.auditTrail = auditTrail;
  }

  // --- Journal consolidé -------------------------------------------------------------------------

  private static String fullName(RapportRepository.Personne person) {
    if (person == null) return "";
    return (nz(person.prenom()) + " " + nz(person.nom())).strip();
  }

  private static String nz(String value) {
    return value == null ? "" : value;
  }

  private static String orElse(String value, String fallback) {
    return value == null || value.isEmpty() ? fallback : value;
  }

  /** -Number(montant) : une dépense nulle reste 0 (JSON.stringify(-0) vaut « 0 »). */
  private static double negative(double value) {
    return value == 0 ? 0 : -value;
  }

  private static <T> List<String> ids(List<T> items, Function<T, String> id) {
    return items.stream().map(id).filter(v -> v != null).distinct().toList();
  }

  public List<Entry> entriesForYear(int year) {
    List<Entry> entries = new ArrayList<>();
    List<RapportRepository.Ticket> transactions = lignes.tickets(year);
    Map<String, RapportRepository.Personne> contribuables = lignes.contribuables(ids(transactions, RapportRepository.Ticket::contribuableId));
    for (RapportRepository.Ticket t : transactions) {
      entries.add(new Entry(t.id(), t.date(), orElse(fullName(contribuables.get(t.contribuableId())), "Inconnu"), "Recette (" + t.categorie() + ")",
          t.montant(), orElse(t.service(), "Paiement taxe"), "recettes"));
    }
    List<RapportRepository.Demande> etatCivil = lignes.demandesEtatCivil(year);
    contribuables = lignes.contribuables(ids(etatCivil, RapportRepository.Demande::contribuableId));
    for (RapportRepository.Demande e : etatCivil) {
      entries.add(new Entry(e.id(), e.date(), orElse(fullName(contribuables.get(e.contribuableId())), "Inconnu"), "Etat Civil", e.montant(),
          orElse(e.libelle(), "Document civil"), "etat-civil"));
    }
    List<RapportRepository.Demande> urbanisme = lignes.dossiersUrbanisme(year);
    contribuables = lignes.contribuables(ids(urbanisme, RapportRepository.Demande::contribuableId));
    for (RapportRepository.Demande u : urbanisme) {
      entries.add(new Entry(u.id(), u.date(), orElse(fullName(contribuables.get(u.contribuableId())), "Inconnu"), "Urbanisme", u.montant(),
          orElse(u.libelle(), "Permis"), "urbanisme"));
    }
    List<RapportRepository.Paiement> market = lignes.paiementsMarche(year);
    Map<String, RapportRepository.Place> places = lignes.places(ids(market, RapportRepository.Paiement::lien));
    Map<String, RapportRepository.Personne> occupants = lignes.contribuables(ids(new ArrayList<>(places.values()), RapportRepository.Place::occupantId));
    for (RapportRepository.Paiement m : market) {
      RapportRepository.Place place = places.get(m.lien());
      RapportRepository.Personne occupant = place == null ? null : occupants.get(place.occupantId());
      entries.add(new Entry(m.id(), m.date(), occupant != null ? fullName(occupant) : "Occupant inconnu", "Marché", m.montant(),
          "Place " + orElse(place == null ? null : place.numeroPlace(), "-"), "marche"));
    }
    List<RapportRepository.Paiement> motos = lignes.paiementsMotos(year);
    Map<String, RapportRepository.Moto> registrations = lignes.motos(ids(motos, RapportRepository.Paiement::lien));
    Map<String, RapportRepository.Personne> owners = lignes.contribuables(ids(new ArrayList<>(registrations.values()), RapportRepository.Moto::proprietaireId));
    for (RapportRepository.Paiement m : motos) {
      RapportRepository.Moto moto = registrations.get(m.lien());
      RapportRepository.Personne owner = moto == null ? null : owners.get(moto.proprietaireId());
      entries.add(new Entry(m.id(), m.date(), owner != null ? fullName(owner) : "Propriétaire inconnu", "Motos", m.montant(),
          "Imm. " + orElse(moto == null ? null : moto.matricule(), "-"), "motos"));
    }
    for (RapportRepository.DemandeBudget b : lignes.demandesBudget(year)) {
      entries.add(new Entry(b.id(), b.date(), orElse(b.service(), "Mairie"), "Dépense", negative(b.montant()),
          orElse(b.motif(), orElse(b.description(), "Dépense budget")), "budget"));
    }
    for (RapportRepository.Formation f : lignes.formations(year)) {
      entries.add(new Entry(f.id(), f.date(), orElse(f.responsable(), "Mairie"), "Formation", negative(f.budget()),
          orElse(f.domaine(), "Prog. Formation"), "formations"));
    }
    for (RapportRepository.Jeune j : lignes.jeunes(year)) {
      entries.add(new Entry(j.id(), j.date(), fullName(j.personne()), "Activité (Jeunesse)", 0, "Inscription jeune", "jeunesse"));
    }
    return entries;
  }

  public List<RapportVues.Ligne> reportData(int year) {
    List<Entry> entries = new ArrayList<>(entriesForYear(year));
    entries.sort(Comparator.comparing(Entry::date).reversed());
    List<RapportVues.Ligne> result = new ArrayList<>();
    for (Entry e : entries) {
      result.add(new RapportVues.Ligne(e.id(), JacksonConfig.iso(e.date()), e.person(), e.type(), e.amount(), e.description(), e.module()));
    }
    return result;
  }

  // --- PDF ---------------------------------------------------------------------------------------

  private static String display(String value) {
    String text = value == null ? "" : value.strip();
    return text.isEmpty() ? "-" : text;
  }

  /** ascii() de RapportService.ts : décomposition puis suppression de tout caractère hors ASCII imprimable. */
  private static String ascii(String value) {
    return java.text.Normalizer.normalize(value, java.text.Normalizer.Form.NFD).replaceAll("[^\\x20-\\x7E]", "");
  }

  private static String pad(String value, int length) {
    String cut = value.length() > length ? value.substring(0, length) : value;
    return cut + " ".repeat(length - cut.length());
  }

  private static List<SimplePdf.Section> ledgerTable(List<Entry> entries) {
    if (entries.isEmpty()) {
      return List.of(new SimplePdf.Section("--- JOURNAL DETAILLE DES OPERATIONS ---", List.of("Aucune operation enregistree pour cette annee.")));
    }
    Map<String, List<Entry>> byMonth = new LinkedHashMap<>();
    for (Entry entry : entries) {
      String month = MONTH.format(entry.date());
      month = month.isEmpty() ? month : month.substring(0, 1).toUpperCase(Locale.ROOT) + month.substring(1);
      byMonth.computeIfAbsent(month, k -> new ArrayList<>()).add(entry);
    }
    String header = "DATE       | OPERATION            | ACTEUR          | MONTANT       | DESCRIPTION";
    String separator = "------------------------------------------------------------------------------------------";
    List<SimplePdf.Section> sections = new ArrayList<>();
    sections.add(new SimplePdf.Section("--- JOURNAL DETAILLE DES OPERATIONS ---", List.of()));
    for (var entry : byMonth.entrySet()) {
      List<String> lines = new ArrayList<>(List.of(header, separator));
      for (Entry item : entry.getValue()) {
        String amount = item.amount() == 0 ? "-" : (item.amount() > 0 ? "+" : "") + Js.localeFr(item.amount());
        lines.add(DAY.format(item.date()) + " | " + pad(ascii(nz(item.type())), 20) + " | " + pad(ascii(nz(item.person())), 15) + " | "
            + pad(amount, 13) + " | " + pad(ascii(nz(item.description())), 20));
      }
      sections.add(new SimplePdf.Section(entry.getKey(), lines));
    }
    return sections;
  }

  /** Contenu d'un reçu ; les champs facultatifs absents s'affichent « - ». */
  public record Recu(String ticketNumber, String date, String time, String contributor, String type, Double amount, String agent, String telephone,
      String nin, String adresse, String reference, String categorie, String service, String quantite, String unite, String tarifUnitaire,
      String modePaiement, String statut, String localisation, String nature, String description) {}

  public Pdf receipt(Actor actor, Recu input) {
    String ticketNumber = nz(input.ticketNumber()).strip();
    String contributor = nz(input.contributor()).strip();
    String type = nz(input.type()).strip();
    double amount = input.amount() == null ? 0 : input.amount();
    if (ticketNumber.isEmpty() || contributor.isEmpty() || type.isEmpty() || !Double.isFinite(amount) || amount <= 0) {
      throw AppException.validation("Les informations du reçu sont incomplètes.");
    }
    List<String> lines = new ArrayList<>(List.of("Commune de Kafountine", "Region de Ziguinchor - Departement de Bignona", "",
        "Numero de recu: " + ticketNumber, "Date: " + display(input.date()), "Heure: " + display(input.time()),
        "Contribuable: " + contributor, "Type de paiement: " + type, "Montant: " + Js.localeFr(amount) + " FCFA"));
    String[][] details = {{"Agent collecteur", input.agent()}, {"Telephone", input.telephone()}, {"NIN", input.nin()}, {"Adresse", input.adresse()},
        {"Reference", input.reference()}, {"Categorie", input.categorie()}, {"Service", input.service()}, {"Quantite", input.quantite()},
        {"Unite", input.unite()}, {"Tarif unitaire", input.tarifUnitaire()}, {"Mode de paiement", input.modePaiement()}, {"Statut", input.statut()},
        {"Localisation", input.localisation()}, {"Nature", input.nature()}, {"Description", input.description()}};
    for (String[] field : details) lines.add(field[0] + ": " + display(field[1]));
    byte[] pdf = SimplePdf.build("Recu " + ticketNumber, List.of(new SimplePdf.Section(null, lines)));
    auditTrail.record(actor, "Export PDF reçu", "recettes", "Export du reçu " + ticketNumber);
    return new Pdf("recu-" + ticketNumber + ".pdf", pdf);
  }

  /** Recette d'un module dans la synthèse du rapport ; `evolution` en pourcentage, facultative. */
  public record Module(String name, double amount, Double evolution) {}

  public record Contribuable(String name, double amount) {}

  public record ReportInput(int year, double total, double tauxRecouvrement, double totalTransactions, double totalContribuables,
      List<Module> modules, List<Contribuable> topContribuables) {}

  public Pdf report(Actor actor, ReportInput input) {
    int year = input.year();
    if (year < 2000 || year > 2100) throw AppException.validation("Année de rapport invalide.");
    List<Entry> entries = new ArrayList<>(entriesForYear(year));
    entries.sort(Comparator.comparing(Entry::date));
    Function<Module, String> module = item -> orElse(item.name(), "Module") + ": " + Js.localeFr(item.amount())
        + " FCFA | Evolution: " + Js.num(item.evolution() == null ? 0 : item.evolution()) + "%";
    List<String> modules = input.modules().isEmpty() ? List.of("Aucune donnée module disponible.") : input.modules().stream().map(module).toList();
    List<String> top = new ArrayList<>();
    for (int i = 0; i < input.topContribuables().size(); i++) {
      Contribuable item = input.topContribuables().get(i);
      top.add("#" + (i + 1) + " " + orElse(item.name(), "-") + ": " + Js.localeFr(item.amount()) + " FCFA");
    }
    if (top.isEmpty()) top.add("Aucun contribuable à afficher.");
    List<SimplePdf.Section> sections = new ArrayList<>();
    sections.add(new SimplePdf.Section("Synthese", List.of("Total annuel: " + Js.localeFr(input.total()) + " FCFA",
        "Taux de recouvrement: " + Js.num(input.tauxRecouvrement()) + "%", "Transactions: " + Js.localeFr(input.totalTransactions()),
        "Contribuables: " + Js.localeFr(input.totalContribuables()))));
    sections.add(new SimplePdf.Section("Repartition par module", modules));
    sections.add(new SimplePdf.Section("Top contribuables", top));
    sections.addAll(ledgerTable(entries));
    byte[] pdf = SimplePdf.build("Rapport annuel " + year, sections);
    auditTrail.record(actor, "Export PDF rapport", "rapports", "Export du rapport annuel " + year + " avec journal detaille");
    return new Pdf("rapport-annuel-" + year + ".pdf", pdf);
  }
}
