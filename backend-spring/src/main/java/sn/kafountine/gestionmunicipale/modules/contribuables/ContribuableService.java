package sn.kafountine.gestionmunicipale.modules.contribuables;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.kafountine.gestionmunicipale.shared.audit.Actor;
import sn.kafountine.gestionmunicipale.shared.audit.AuditTrail;
import sn.kafountine.gestionmunicipale.shared.errors.AppException;
import sn.kafountine.gestionmunicipale.shared.http.Api;
import sn.kafountine.gestionmunicipale.shared.persistence.Db;
import sn.kafountine.gestionmunicipale.shared.validation.Input;

/** Règles métier des contribuables ; SQL dans {@link ContribuableRepository}. */
@Service
public class ContribuableService {
  private final ContribuableRepository contribuables;
  private final AuditTrail auditTrail;

  public ContribuableService(ContribuableRepository contribuables, AuditTrail auditTrail) {
    this.contribuables = contribuables;
    this.auditTrail = auditTrail;
  }

  private Map<String, Object> findById(String id) {
    return contribuables.parId(id);
  }

  private Map<String, Object> findByNin(String nin) {
    return contribuables.parNin(nin);
  }

  private Map<String, Object> findByTelephone(String telephone) {
    return contribuables.parTelephone(telephone);
  }

  public ContribuableVues.Telephone checkTelephone(String telephone) {
    Map<String, Object> contribuable = findByTelephone(telephone);
    return new ContribuableVues.Telephone(contribuable != null, ContribuableVues.contribuable(contribuable));
  }

  public ContribuableVues.Page list(String search, Boolean isActive, int page, int limit) {
    List<ContribuableVues.Contribuable> data = contribuables.page(search, isActive, limit, (long) (page - 1) * limit).stream()
        .map(ContribuableVues::contribuable).toList();
    long total = contribuables.compter(search, isActive);
    return new ContribuableVues.Page(data, Api.map("page", page, "limit", limit, "total", total));
  }

  @Transactional
  public ContribuableVues.Contribuable create(Map<String, Object> input) {
    String nin = input.get("nin") == null || input.get("nin").toString().isBlank() ? null : input.get("nin").toString().strip();
    String telephone = (String) input.get("telephone");
    if (nin != null && findByNin(nin) != null) {
      throw AppException.conflict("Ce numéro de carte d'identité (NIN) est déjà utilisé par un autre contribuable");
    }
    if (findByTelephone(telephone) != null) {
      throw AppException.conflict("Ce numéro de téléphone est déjà utilisé par un autre contribuable");
    }
    String id = Db.uuid();
    Map<String, Object> valeurs = new LinkedHashMap<>();
    valeurs.put("id", id);
    valeurs.put("nin", nin);
    valeurs.put("nom", input.get("nom"));
    valeurs.put("prenom", input.get("prenom"));
    valeurs.put("dateNaiss", date((String) input.get("dateNaiss")));
    valeurs.put("lieuNaiss", input.get("lieuNaiss"));
    valeurs.put("adresse", input.get("adresse"));
    valeurs.put("telephone", telephone);
    valeurs.put("email", blankToNull(input.get("email")));
    valeurs.put("profession", blankToNull(input.get("profession")));
    valeurs.put("typeContribuable", input.get("typeContribuable") == null || input.get("typeContribuable").toString().isEmpty() ? "PARTICULIER" : input.get("typeContribuable"));
    valeurs.put("zone", blankToNull(input.get("zone")));
    valeurs.put("montantImpot", input.get("montantImpot") == null ? 0.0 : input.get("montantImpot"));
    valeurs.put("isActive", !Boolean.FALSE.equals(input.get("isActive")));
    contribuables.inserer(valeurs, Instant.now());
    return ContribuableVues.contribuable(findById(id));
  }

  private static Object blankToNull(Object value) {
    return value == null || value.toString().isEmpty() ? null : value;
  }

  /** new Date(chaîne) côté Node : une date invalide fait échouer l'écriture. */
  private static Instant date(String value) {
    Instant instant = Input.parseDate(value);
    if (instant == null) throw new IllegalArgumentException("Date invalide : " + value);
    return instant;
  }

  private static final List<String> UPDATABLE = List.of("nin", "nom", "prenom", "lieuNaiss", "adresse", "telephone", "email", "profession",
      "typeContribuable", "zone", "montantImpot", "isActive");

  @Transactional
  public ContribuableVues.Contribuable update(String id, Map<String, Object> input) {
    Map<String, Object> existing = findById(id);
    if (existing == null) throw AppException.notFound("Contribuable introuvable");
    Object nin = input.get("nin");
    if (nin != null && !nin.toString().isEmpty() && !nin.equals(existing.get("nin")) && findByNin(nin.toString()) != null) {
      throw AppException.conflict("Ce numéro de carte d'identité (NIN) est déjà utilisé par un autre contribuable");
    }
    Object telephone = input.get("telephone");
    if (telephone != null && !telephone.toString().isEmpty() && !telephone.equals(existing.get("telephone")) && findByTelephone(telephone.toString()) != null) {
      throw AppException.conflict("Ce numéro de téléphone est déjà utilisé par un autre contribuable");
    }
    Map<String, Object> changes = new LinkedHashMap<>();
    for (String key : UPDATABLE) {
      if (input.containsKey(key) && input.get(key) != null) changes.put(key, input.get(key));
    }
    // Un NIN effacé devient NULL : plusieurs fiches sans CNI ne se heurtent pas à l'unicité.
    if ("".equals(changes.get("nin"))) changes.put("nin", null);
    Object dateNaiss = input.get("dateNaiss");
    if (dateNaiss != null && !dateNaiss.toString().isEmpty()) changes.put("dateNaiss", date(dateNaiss.toString()));
    contribuables.modifier(id, changes, Instant.now());
    return ContribuableVues.contribuable(findById(id));
  }

  private static String plural(long count, String singular, String pluralForm) {
    return count + " " + (count > 1 ? pluralForm : singular);
  }

  /** Refusée si des tickets, actes, dossiers ou motos sont rattachés (la cascade effacerait des recettes). */
  @Transactional
  public void delete(Actor actor, String id) {
    Map<String, Object> existing = findById(id);
    if (existing == null) throw AppException.notFound("Contribuable introuvable");
    ContribuableRepository.Rattachements r = contribuables.rattachements(id);
    List<String> parts = new ArrayList<>();
    long tickets = r.tickets();
    long etatCivil = r.etatCivil();
    long urbanisme = r.urbanisme();
    long motos = r.motos();
    if (tickets > 0) parts.add(plural(tickets, "ticket", "tickets"));
    if (etatCivil > 0) parts.add(plural(etatCivil, "demande d'état civil", "demandes d'état civil"));
    if (urbanisme > 0) parts.add(plural(urbanisme, "dossier d'urbanisme", "dossiers d'urbanisme"));
    if (motos > 0) parts.add(plural(motos, "moto", "motos"));
    if (!parts.isEmpty()) {
      throw AppException.conflict("Suppression impossible : ce contribuable a " + String.join(", ", parts)
          + ". Désactivez plutôt sa fiche pour conserver l'historique.");
    }
    contribuables.supprimer(id);
    String name = ("Suppression de la fiche " + nz(existing.get("prenom")) + " " + nz(existing.get("nom")) + (existing.get("nin") == null ? "" : " (" + existing.get("nin") + ")")).replaceAll("\\s+", " ");
    auditTrail.record(actor, "Suppression contribuable", "Contribuables", name, "warning");
  }

  private static String nz(Object value) {
    return value == null ? "" : value.toString();
  }
}
