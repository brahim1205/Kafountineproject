package sn.kafountine.gestionmunicipale.shared.validation;

import sn.kafountine.gestionmunicipale.shared.errors.AppException;
import sn.kafountine.gestionmunicipale.shared.text.Formats;
import java.time.Instant;
import java.time.Year;
import java.util.Map;

/** Contrôles communs : identifiant, année, pagination. */
public final class Common {
  public static final String[] MODES_PAIEMENT = {"ESPECE", "VIREMENT", "MOBILE_MONEY", "CHEQUE"};

  private static final Instant NAISSANCE_MIN = Instant.parse("1900-01-01T00:00:00Z");

  private Common() {}

  /** resourceIdParamsSchema : identifiant UUID dans le chemin. */
  public static String id(String value) {
    Input input = Input.params(Map.of("id", value == null ? "" : value));
    String id = input.str("id").noTrim().uuid("Identifiant invalide").required();
    input.check();
    return id;
  }

  /** yearSchema optionnel d'une requête (entier entre 2000 et 2100). */
  public static Integer year(Input query) {
    return query.num("year").integer().min(2000, null).max(2100, null).optionalInt();
  }

  /** Date de naissance exigée : lisible, pas dans le futur ni avant 1900. */
  public static Instant dateNaissance(String value) {
    Instant naissance = Formats.dateExigee(value);
    if (naissance.isAfter(Instant.now())) throw AppException.validation("La date de naissance ne peut pas être dans le futur.");
    if (naissance.isBefore(NAISSANCE_MIN)) throw AppException.validation("La date de naissance est trop ancienne.");
    return naissance;
  }

  /** Un paiement ne s'enregistre que sur l'année en cours : les années passées sont closes. */
  public static void assertOpenYear(Integer year) {
    if (year != null && year != 0 && year != Year.now().getValue()) {
      throw AppException.forbidden("Cette année est close : aucun paiement ne peut y être enregistré.");
    }
  }

  /** Une écriture d'une année passée ne se modifie plus : ses comptes sont arrêtés. */
  public static void assertRecordYearOpen(int year) {
    if (year != Year.now().getValue()) {
      throw AppException.forbidden("Cette année est close : cet enregistrement ne peut plus être modifié.");
    }
  }

  /** Année demandée, sinon l'année en cours. */
  public static int yearOrCurrent(Integer year) {
    return year == null ? Year.now().getValue() : year;
  }

  /** yearQuerySchema : seule clé acceptée « year ». */
  public static int yearQuery(Map<String, String[]> parameters) {
    Input query = Input.query(parameters);
    Integer year = year(query);
    query.check();
    return yearOrCurrent(year == null || year == 0 ? null : year);
  }

  /** Page demandée d'une liste : le paramètre « page » active la pagination côté serveur. */
  public record Paging(int page, int limit) {
    public long offset() {
      return (long) (page - 1) * limit;
    }

    public java.util.Map<String, Object> meta(long total) {
      java.util.Map<String, Object> meta = new java.util.LinkedHashMap<>();
      meta.put("page", page);
      meta.put("limit", limit);
      meta.put("total", total);
      meta.put("totalPages", Math.max(1, (long) Math.ceil((double) total / limit)));
      return meta;
    }
  }

  public static final int DEFAULT_PAGE_SIZE = 50;

  /** Null si la liste n'est pas demandée page par page. */
  public static Paging paging(Integer page, Integer limit) {
    if (page == null) return null;
    return new Paging(Math.max(1, page), limit == null ? DEFAULT_PAGE_SIZE : Math.max(1, limit));
  }

  /** yearLimitQuerySchema : year et limit (1 à 500, non utilisé par les listes). */
  public static int yearLimitQuery(Map<String, String[]> parameters) {
    Input query = Input.query(parameters);
    Integer year = year(query);
    query.num("limit").integer().min(1).max(500).optionalInt();
    query.check();
    return yearOrCurrent(year == null || year == 0 ? null : year);
  }
}
