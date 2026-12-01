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

  private Contribuable findById(String id) {
    return contribuables.parId(id);
  }

  private Contribuable findByNin(String nin) {
    return contribuables.parNin(nin);
  }

  private Contribuable findByTelephone(String telephone) {
    return contribuables.parTelephone(telephone);
  }

  public ContribuableVues.Telephone checkTelephone(String telephone) {
    Contribuable contribuable = findByTelephone(telephone);
    return new ContribuableVues.Telephone(contribuable != null, contribuable);
  }

  public ContribuableVues.Page list(String search, Boolean isActive, int page, int limit) {
    List<Contribuable> data = contribuables.page(search, isActive, limit, (long) (page - 1) * limit);
    long total = contribuables.compter(search, isActive);
    return new ContribuableVues.Page(data, Api.map("page", page, "limit", limit, "total", total));
  }

  @Transactional
  public Contribuable create(ContribuableInput input) {
    String nin = input.nin() == null || input.nin().isBlank() ? null : input.nin().strip();
    if (nin != null && findByNin(nin) != null) {
      throw AppException.conflict("Ce numéro de carte d'identité (NIN) est déjà utilisé par un autre contribuable");
    }
    if (findByTelephone(input.telephone()) != null) {
      throw AppException.conflict("Ce numéro de téléphone est déjà utilisé par un autre contribuable");
    }
    String id = Db.uuid();
    Map<String, Object> valeurs = new LinkedHashMap<>();
    valeurs.put("id", id);
    valeurs.put("nin", nin);
    valeurs.put("nom", input.nom());
    valeurs.put("prenom", input.prenom());
    valeurs.put("dateNaiss", date(input.dateNaiss()));
    valeurs.put("lieuNaiss", input.lieuNaiss());
    valeurs.put("adresse", input.adresse());
    valeurs.put("telephone", input.telephone());
    valeurs.put("email", blankToNull(input.email()));
    valeurs.put("profession", blankToNull(input.profession()));
    valeurs.put("typeContribuable", blankToNull(input.typeContribuable()) == null ? "PARTICULIER" : input.typeContribuable());
    valeurs.put("zone", blankToNull(input.zone()));
    valeurs.put("montantImpot", input.montantImpot() == null ? 0.0 : input.montantImpot());
    valeurs.put("isActive", !Boolean.FALSE.equals(input.isActive()));
    contribuables.inserer(valeurs, Instant.now());
    return findById(id);
  }

  private static String blankToNull(String value) {
    return value == null || value.isEmpty() ? null : value;
  }

  /** new Date(chaîne) côté Node : une date invalide fait échouer l'écriture. */
  private static Instant date(String value) {
    Instant instant = Input.parseDate(value);
    if (instant == null) throw new IllegalArgumentException("Date invalide : " + value);
    return instant;
  }

  private static void siPresent(Map<String, Object> changes, String colonne, Object valeur) {
    if (valeur != null) changes.put(colonne, valeur);
  }

  @Transactional
  public Contribuable update(String id, ContribuableInput input) {
    Contribuable existing = findById(id);
    if (existing == null) throw AppException.notFound("Contribuable introuvable");
    String nin = input.nin();
    if (nin != null && !nin.isEmpty() && !nin.equals(existing.nin()) && findByNin(nin) != null) {
      throw AppException.conflict("Ce numéro de carte d'identité (NIN) est déjà utilisé par un autre contribuable");
    }
    String telephone = input.telephone();
    if (telephone != null && !telephone.isEmpty() && !telephone.equals(existing.telephone()) && findByTelephone(telephone) != null) {
      throw AppException.conflict("Ce numéro de téléphone est déjà utilisé par un autre contribuable");
    }
    Map<String, Object> changes = new LinkedHashMap<>();
    // Un NIN effacé devient NULL : plusieurs fiches sans CNI ne se heurtent pas à l'unicité.
    if (nin != null) changes.put("nin", nin.isEmpty() ? null : nin);
    siPresent(changes, "nom", input.nom());
    siPresent(changes, "prenom", input.prenom());
    siPresent(changes, "lieuNaiss", input.lieuNaiss());
    siPresent(changes, "adresse", input.adresse());
    siPresent(changes, "telephone", telephone);
    siPresent(changes, "email", input.email());
    siPresent(changes, "profession", input.profession());
    siPresent(changes, "typeContribuable", input.typeContribuable());
    siPresent(changes, "zone", input.zone());
    siPresent(changes, "montantImpot", input.montantImpot());
    siPresent(changes, "isActive", input.isActive());
    if (input.dateNaiss() != null && !input.dateNaiss().isEmpty()) changes.put("dateNaiss", date(input.dateNaiss()));
    contribuables.modifier(id, changes, Instant.now());
    return findById(id);
  }

  private static String plural(long count, String singular, String pluralForm) {
    return count + " " + (count > 1 ? pluralForm : singular);
  }

  /** Refusée si des tickets, actes, dossiers ou motos sont rattachés (la cascade effacerait des recettes). */
  @Transactional
  public void delete(Actor actor, String id) {
    Contribuable existing = findById(id);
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
    String name = ("Suppression de la fiche " + nz(existing.prenom()) + " " + nz(existing.nom()) + (existing.nin() == null ? "" : " (" + existing.nin() + ")")).replaceAll("\\s+", " ");
    auditTrail.record(actor, "Suppression contribuable", "Contribuables", name, "warning");
  }

  private static String nz(Object value) {
    return value == null ? "" : value.toString();
  }
}
