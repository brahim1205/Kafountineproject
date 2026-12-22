package sn.kafountine.gestionmunicipale.modules.urbanisme;

import java.time.Year;
import java.time.Instant;
import java.time.ZoneOffset;
import sn.kafountine.gestionmunicipale.shared.validation.Common;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Pattern;
import sn.kafountine.gestionmunicipale.modules.caisse.CaisseOuverte;
import sn.kafountine.gestionmunicipale.modules.notifications.AlerteRoles;
import sn.kafountine.gestionmunicipale.modules.transactions.TaxCatalog;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.kafountine.gestionmunicipale.shared.audit.Actor;
import sn.kafountine.gestionmunicipale.shared.audit.AuditTrail;
import sn.kafountine.gestionmunicipale.shared.domain.ContribuableLookup;
import sn.kafountine.gestionmunicipale.shared.errors.AppException;
import sn.kafountine.gestionmunicipale.shared.numbering.NumeroSequence;
import sn.kafountine.gestionmunicipale.shared.persistence.Db;

/** Règles métier des dossiers d'urbanisme ; SQL dans {@link UrbanismeRepository}. */
@Service
public class UrbanismeService {
  static final String CATEGORIE = "urbanisme-habitat";

  /** Type de dossier ; {@code auMetreCarre} : le tarif se multiplie par la surface. */
  record Type(String id, String nom, double tarif, boolean auMetreCarre) {}

  /** « m2 », « m² », « m2/an », « par m² »… */
  private static final Pattern UNITE_SURFACE = Pattern.compile("(par )?m[2²](/an)?");

  /** Anciens codes, hors du catalogue des tarifs (dossiers déjà enregistrés). */
  private static final Map<String, Type> TYPE_CATALOG = new LinkedHashMap<>();

  static {
    Type permis = new Type("permis-construire", "Permis de construire", 25000, false);
    Type travaux = new Type("autorisation-travaux", "Autorisation de travaux", 2500, false);
    Type conformite = new Type("certificat-conformite", "Certificat de conformité", 2000, false);
    Type titre = new Type("titre-foncier", "Titre foncier", 10000, false);
    TYPE_CATALOG.put("permis-construire", permis);
    TYPE_CATALOG.put("permis de construire", permis);
    TYPE_CATALOG.put("autorisation-travaux", travaux);
    TYPE_CATALOG.put("autorisation de travaux", travaux);
    TYPE_CATALOG.put("certificat-conformite", conformite);
    TYPE_CATALOG.put("certificat de conformité", conformite);
    TYPE_CATALOG.put("titre-foncier", titre);
    TYPE_CATALOG.put("titre foncier", titre);
  }

  private final UrbanismeRepository dossiers;
  private final ContribuableLookup contribuables;
  private final AuditTrail auditTrail;
  private final NumeroSequence numeros;

  private final CaisseOuverte caisse;
  private final TaxCatalog catalog;
  private final AlerteRoles alertes;

  /** Rôles prévenus sur-le-champ d'un dossier déposé : ceux qui peuvent le trancher. */
  static final Set<String> ROLES_PREVENUS = Set.of("ADMIN", "SUPER_ADMIN", "REGISSEUR");

  public UrbanismeService(UrbanismeRepository dossiers, ContribuableLookup contribuables, AuditTrail auditTrail, NumeroSequence numeros,
      CaisseOuverte caisse, TaxCatalog catalog, AlerteRoles alertes) {
    this.alertes = alertes;
    this.catalog = catalog;
    this.caisse = caisse;
    this.dossiers = dossiers;
    this.contribuables = contribuables;
    this.auditTrail = auditTrail;
    this.numeros = numeros;
  }

  /** Le type vient du catalogue des tarifs, celui que l'écran propose ; à défaut, d'un ancien code. */
  Type resolveType(String type) {
    String normalized = type.strip().toLowerCase(Locale.ROOT);
    for (TaxCatalog.Service service : catalog.listServices(CATEGORIE)) {
      if (normalized.equals(service.id()) || normalized.equalsIgnoreCase(service.nom())) {
        return new Type(service.id(), service.nom(), service.tarif(), auMetreCarre(service));
      }
    }
    Type known = TYPE_CATALOG.get(normalized);
    return known != null ? known : new Type(normalized.isEmpty() ? "dossier-urbanisme" : normalized, type.strip(), 2500, false);
  }

  private static boolean auMetreCarre(TaxCatalog.Service service) {
    return "surface".equals(service.calcul())
        || service.unite() != null && UNITE_SURFACE.matcher(service.unite().strip().toLowerCase(Locale.ROOT)).matches();
  }

  static String normalizeStatus(String status) {
    String normalized = status.strip().toUpperCase(Locale.ROOT);
    return normalized.equals("VALIDE") || normalized.equals("REJETE") || normalized.equals("EN_ATTENTE") ? normalized : "EN_ATTENTE";
  }

  public UrbanismeVues.Page list(int page, int limit, int year, String statut) {
    List<UrbanismeVues.Dossier> data = new ArrayList<>();
    for (DossierUrbanisme d : dossiers.page(year, statut, limit, (long) (page - 1) * limit)) data.add(UrbanismeVues.dossier(d));
    return new UrbanismeVues.Page(data, dossiers.compter(year, statut));
  }

  private DossierUrbanisme findById(String id) {
    return dossiers.parId(id);
  }

  public UrbanismeVues.Dossier show(String id) {
    DossierUrbanisme dossier = findById(id);
    if (dossier == null) throw AppException.notFound("Dossier d'urbanisme introuvable.");
    return UrbanismeVues.dossier(dossier);
  }

  static double montantOfficiel(Type type, Double surface) {
    return type.auMetreCarre() ? type.tarif() * Math.max(1, surface == null || surface == 0 ? 1 : surface) : type.tarif();
  }

  /** Valider ou rejeter un dossier : régisseur ou super administrateur. */
  private static boolean peutTrancher(Actor actor) {
    return actor != null && ("SUPER_ADMIN".equalsIgnoreCase(actor.role()) || "REGISSEUR".equalsIgnoreCase(actor.role()));
  }

  /** L'administrateur, en consultation seule ailleurs, tranche un dossier en attente : il n'en change que le statut. */
  private static boolean estAdministrateur(Actor actor) {
    return actor != null && "ADMIN".equalsIgnoreCase(actor.role());
  }

  private static boolean recette(String statut) {
    return "VALIDE".equals(statut);
  }

  public record Input(String contribuableId, String type, String description, Double surface, String localisation, String nature, Double montant,
      String statut, boolean descriptionProvided, boolean localisationProvided, boolean natureProvided, String modePaiement) {}

  private static String trimmedOrNull(String value) {
    return value != null && !value.isEmpty() ? value.strip() : null;
  }

  @Transactional
  public UrbanismeVues.Dossier create(Actor actor, Input input) {
    String contribuableId = input.contribuableId() == null ? "" : input.contribuableId().strip();
    String type = input.type() == null ? "" : input.type().strip();
    if (contribuableId.isEmpty() || type.isEmpty()) throw AppException.validation("Le contribuable et le type de dossier d'urbanisme sont requis.");
    ContribuableLookup.Resume contribuable = contribuables.findById(contribuableId);
    if (contribuable == null) throw AppException.notFound("Contribuable introuvable.");
    Type urbanismeType = resolveType(type);
    Double surface = input.surface();
    if (surface != null && surface < 0) throw AppException.validation("La surface du dossier d'urbanisme est invalide.");
    double tarifOfficiel = montantOfficiel(urbanismeType, surface);
    // Le montant suit le tarif officiel : seul le super administrateur peut en saisir un autre (reprise, correction).
    double montant = input.montant() != null && (actor != null && actor.estSuperAdmin()) ? input.montant() : tarifOfficiel;
    if (montant < 0) throw AppException.validation("Le montant du dossier d'urbanisme est invalide.");
    int year = Year.now().getValue();
    String role = actor.role() == null ? "" : actor.role().strip().toUpperCase(Locale.ROOT);
    String defaultStatus = role.equals("ADMIN") || role.equals("SUPER_ADMIN") ? "VALIDE" : "EN_ATTENTE";
    String numero = numeros.next(NumeroSequence.Series.URBANISME, year);
    String statut = input.statut() != null && !input.statut().isEmpty() ? normalizeStatus(input.statut()) : defaultStatus;
    // L'agent dépose le dossier ; le valider ou le rejeter revient au régisseur (ou à l'administrateur, en modification).
    if (!peutTrancher(actor) && !"EN_ATTENTE".equals(statut)) {
      throw AppException.forbidden("Un dossier déposé reste en attente : sa validation revient au régisseur.");
    }
    if (recette(statut)) caisse.assertOuverte(actor.userId(), Instant.now());
    DossierUrbanisme dossier = dossiers.inserer(Db.uuid(), numero, contribuable.id(), actor.userId(), year, new UrbanismeRepository.Dossier(
        urbanismeType.id(), trimmedOrNull(input.description()), surface, trimmedOrNull(input.localisation()), trimmedOrNull(input.nature()), montant,
        statut, input.modePaiement() == null ? "ESPECE" : input.modePaiement(),
        recette(statut) ? Instant.now() : null, recette(statut) ? actor.userId() : null)).avec(DossierUrbanisme.Demandeur.de(contribuable), null, null);
    auditTrail.record(actor, "Création dossier urbanisme", "Urbanisme", "Dossier " + dossier.numero() + " créé (" + urbanismeType.nom() + ")");
    if ("EN_ATTENTE".equals(statut)) {
      alertes.alerter(ROLES_PREVENUS, "alerte", "Dossier d'urbanisme à valider",
          "Dossier " + dossier.numero() + " (" + urbanismeType.nom() + ") déposé : il attend une validation.", montant,
          contribuable.nomComplet(), null);
    }
    return UrbanismeVues.dossier(dossier);
  }

  private static String keepOrClear(boolean provided, String value, String existing) {
    if (!provided) return existing;
    String trimmed = value == null ? "" : value.strip();
    return trimmed.isEmpty() ? null : trimmed;
  }

  @Transactional
  public UrbanismeVues.Dossier update(Actor actor, String id, Input input) {
    DossierUrbanisme existing = findById(id);
    if (existing == null) throw AppException.notFound("Dossier d'urbanisme introuvable.");
    Common.assertRecordYearOpen(existing.year() == null ? 0 : existing.year());
    Double surface = input.surface() != null ? input.surface() : existing.surface();
    if (input.surface() != null && input.surface() < 0) throw AppException.validation("La surface du dossier d'urbanisme est invalide.");
    double montant = input.montant() != null ? input.montant() : existing.montant();
    if (input.montant() != null && input.montant() < 0) throw AppException.validation("Le montant du dossier d'urbanisme est invalide.");
    String statut = input.statut() != null && !input.statut().isEmpty() ? normalizeStatus(input.statut()) : existing.statut();
    if (estAdministrateur(actor)) {
      boolean autreChamp = input.type() != null || input.surface() != null || input.montant() != null || input.modePaiement() != null
          || input.descriptionProvided() || input.localisationProvided() || input.natureProvided();
      if (autreChamp || !"EN_ATTENTE".equals(existing.statut()) || "EN_ATTENTE".equals(statut)) {
        throw AppException.forbidden("L'administrateur peut seulement valider ou rejeter un dossier en attente.");
      }
    } else if (!peutTrancher(actor) && !String.valueOf(statut).equals(existing.statut())) {
      throw AppException.forbidden("La validation ou le rejet d'un dossier revient au régisseur ou à l'administrateur.");
    }
    if (!peutTrancher(actor) && !estAdministrateur(actor) && !"EN_ATTENTE".equals(existing.statut())) {
      throw AppException.forbidden("Ce dossier a déjà été tranché : seul le régisseur peut le modifier.");
    }
    if (!(actor != null && actor.estSuperAdmin()) && (input.montant() != null || input.type() != null || input.surface() != null)) {
      // Hors super administrateur, le montant est recalculé au tarif officiel du type et de la surface.
      Type typeFinal = resolveType(input.type() != null && !input.type().isEmpty() ? input.type() : existing.type());
      montant = montantOfficiel(typeFinal, surface);
    }
    boolean etaitRecette = recette(existing.statut());
    Instant encaisseLe = existing.encaisseLe();
    String encaissePar = existing.encaissePar();
    if (recette(statut) != etaitRecette) {
      caisse.assertOuverte(etaitRecette ? existing.encaissePar() : actor.userId(), etaitRecette ? existing.encaisseLe() : Instant.now());
      encaisseLe = etaitRecette ? null : Instant.now();
      encaissePar = etaitRecette ? null : actor.userId();
    } else if (etaitRecette && montant != existing.montant()) {
      caisse.assertOuverte(existing.encaissePar(), existing.encaisseLe());
    }
    DossierUrbanisme dossier = dossiers.modifier(id, existing.numero(), new UrbanismeRepository.Dossier(
        input.type() != null && !input.type().isEmpty() ? resolveType(input.type()).id() : existing.type(),
        keepOrClear(input.descriptionProvided(), input.description(), existing.description()), surface,
        keepOrClear(input.localisationProvided(), input.localisation(), existing.localisation()),
        keepOrClear(input.natureProvided(), input.nature(), existing.nature()), montant,
        statut, input.modePaiement(), encaisseLe, encaissePar)).avec(existing.demandeur(), existing.agentNom(), existing.agentPrenom());
    auditTrail.record(actor, "Mise à jour dossier urbanisme", "Urbanisme", "Dossier " + dossier.numero() + " mis à jour (" + dossier.statut() + ")",
        "REJETE".equals(dossier.statut()) ? "warning" : "success");
    return UrbanismeVues.dossier(dossier);
  }

  @Transactional
  public void delete(Actor actor, String id) {
    DossierUrbanisme existing = findById(id);
    if (existing == null) throw AppException.notFound("Dossier d'urbanisme introuvable.");
    Common.assertRecordYearOpen(existing.year() == null ? 0 : existing.year());
    if (recette(existing.statut())) throw AppException.conflict("Ce dossier est validé et compte dans les recettes : rejetez-le au lieu de le supprimer.");
    dossiers.supprimer(id);
    auditTrail.record(actor, "Suppression dossier urbanisme", "Urbanisme",
        "Suppression du dossier " + existing.numero() + " (" + existing.type() + ")", "warning");
  }

  public UrbanismeVues.Statistiques stats(int year) {
    List<UrbanismeRepository.Resume> rows = dossiers.pourStatistiques(year);
    long enAttente = rows.stream().filter(r -> "EN_ATTENTE".equals(r.statut())).count();
    long valide = rows.stream().filter(r -> "VALIDE".equals(r.statut())).count();
    long rejete = rows.stream().filter(r -> "REJETE".equals(r.statut())).count();
    double total = 0;
    double recettes = 0;
    double montantEnAttente = 0;
    // Par type de demande et par mois (dépôts, et recettes des dossiers validés au mois de leur validation).
    Map<String, double[]> parType = new TreeMap<>();
    double[][] parMois = new double[12][3];
    for (UrbanismeRepository.Resume row : rows) {
      double montant = row.montant();
      String statut = row.statut();
      total += montant;
      if (recette(statut)) recettes += montant;
      if ("EN_ATTENTE".equals(statut)) montantEnAttente += montant;
      double[] t = parType.computeIfAbsent(String.valueOf(row.type()), k -> new double[4]);
      t[0]++;
      if ("VALIDE".equals(statut)) { t[1]++; t[3] += montant; }
      if ("REJETE".equals(statut)) t[2]++;
      Instant depot = row.createdAt();
      if (depot != null) parMois[depot.atZone(ZoneOffset.UTC).getMonthValue() - 1][0]++;
      Instant encaisse = row.encaisseLe();
      if (recette(statut)) {
        Instant quand = encaisse != null ? encaisse : depot;
        if (quand != null) {
          int mois = quand.atZone(ZoneOffset.UTC).getMonthValue() - 1;
          parMois[mois][1]++;
          parMois[mois][2] += montant;
        }
      }
    }
    List<UrbanismeVues.ParType> types = new ArrayList<>();
    parType.forEach((type, t) -> types.add(new UrbanismeVues.ParType(type, (long) t[0], (long) t[1], (long) t[2], t[3])));
    List<UrbanismeVues.ParMois> mois = new ArrayList<>();
    for (int m = 0; m < 12; m++) {
      mois.add(new UrbanismeVues.ParMois(String.format("%d-%02d", year, m + 1), (long) parMois[m][0], (long) parMois[m][1], parMois[m][2]));
    }
    return new UrbanismeVues.Statistiques(rows.size(), enAttente, valide, rejete, total, rows.size(), enAttente, valide, rejete, recettes,
        montantEnAttente, types, mois);
  }
}
