package sn.kafountine.gestionmunicipale.modules.rapports;

import java.time.Instant;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import org.springframework.stereotype.Repository;
import sn.kafountine.gestionmunicipale.shared.persistence.Db;

/**
 * Lecture des opérations d'une année et de leurs relations pour le journal des recettes et dépenses.
 * Chaque source est lue de la plus ancienne à la plus récente (date de création).
 */
@Repository
public class RapportRepository {
  /** Ticket : sa date d'opération si elle existe, sinon sa date de création. */
  public record Ticket(String id, Instant date, String contribuableId, String categorie, String service, double montant) {}

  /** Demande d'état civil ou dossier d'urbanisme : `libelle` est le type de document ou de dossier. */
  public record Demande(String id, Instant date, String contribuableId, String libelle, double montant) {}

  /** Paiement du marché ou des motos : `lien` désigne la place ou la moto ; date de paiement, sinon de création. */
  public record Paiement(String id, Instant date, String lien, double montant) {}

  public record Place(String numeroPlace, String occupantId) {}

  public record Moto(String matricule, String proprietaireId) {}

  public record Personne(String prenom, String nom) {}

  public record DemandeBudget(String id, Instant date, String service, double montant, String motif, String description) {}

  public record Formation(String id, Instant date, String responsable, double budget, String domaine) {}

  public record Jeune(String id, Instant date, Personne personne) {}

  private final Db db;

  public RapportRepository(Db db) {
    this.db = db;
  }

  private List<Map<String, Object>> annee(String table, int year) {
    return db.list("SELECT * FROM \"" + table + "\" WHERE \"year\" = :year ORDER BY \"createdAt\" ASC", Db.params("year", year));
  }

  private <T> Map<String, T> parId(String table, Collection<String> ids, Function<Map<String, Object>, T> lecture) {
    Map<String, T> result = new LinkedHashMap<>();
    if (ids.isEmpty()) return result;
    for (Map<String, Object> row : db.list("SELECT * FROM \"" + table + "\" WHERE \"id\" IN (:ids)", Db.params("ids", List.copyOf(ids)))) {
      result.put(Db.str(row, "id"), lecture.apply(row));
    }
    return result;
  }

  private static Instant dateOuCreation(Map<String, Object> r, String colonne) {
    Instant date = Db.date(r, colonne);
    return date != null ? date : Db.date(r, "createdAt");
  }

  public List<Ticket> tickets(int year) {
    return annee("Transaction", year).stream().map(r -> new Ticket(Db.str(r, "id"), dateOuCreation(r, "date"), Db.str(r, "contribuableId"),
        Db.str(r, "categorie"), Db.str(r, "service"), Db.num(r, "montant"))).toList();
  }

  public List<Demande> demandesEtatCivil(int year) {
    return annee("EtatCivilRequest", year).stream().map(r -> new Demande(Db.str(r, "id"), Db.date(r, "createdAt"), Db.str(r, "contribuableId"),
        Db.str(r, "typeDocument"), Db.num(r, "montant"))).toList();
  }

  public List<Demande> dossiersUrbanisme(int year) {
    return annee("UrbanismeCase", year).stream().map(r -> new Demande(Db.str(r, "id"), Db.date(r, "createdAt"), Db.str(r, "contribuableId"),
        Db.str(r, "type"), Db.num(r, "montant"))).toList();
  }

  public List<Paiement> paiementsMarche(int year) {
    return annee("MarketPayment", year).stream()
        .map(r -> new Paiement(Db.str(r, "id"), dateOuCreation(r, "datePaiement"), Db.str(r, "placeId"), Db.num(r, "montant"))).toList();
  }

  public List<Paiement> paiementsMotos(int year) {
    return annee("MotoPayment", year).stream()
        .map(r -> new Paiement(Db.str(r, "id"), dateOuCreation(r, "datePaiement"), Db.str(r, "motoId"), Db.num(r, "montant"))).toList();
  }

  public List<DemandeBudget> demandesBudget(int year) {
    return annee("BudgetRequest", year).stream().map(r -> new DemandeBudget(Db.str(r, "id"), Db.date(r, "createdAt"), Db.str(r, "service"),
        Db.num(r, "montant"), Db.str(r, "motif"), Db.str(r, "description"))).toList();
  }

  public List<Formation> formations(int year) {
    return annee("TrainingProgram", year).stream().map(r -> new Formation(Db.str(r, "id"), Db.date(r, "createdAt"), Db.str(r, "responsable"),
        Db.num(r, "budget"), Db.str(r, "domaine"))).toList();
  }

  public List<Jeune> jeunes(int year) {
    return annee("YouthProfile", year).stream()
        .map(r -> new Jeune(Db.str(r, "id"), Db.date(r, "createdAt"), new Personne(Db.str(r, "prenom"), Db.str(r, "nom")))).toList();
  }

  /** Prénom et nom des contribuables, par id. */
  public Map<String, Personne> contribuables(Collection<String> ids) {
    return parId("Contribuable", ids, r -> new Personne(Db.str(r, "prenom"), Db.str(r, "nom")));
  }

  public Map<String, Place> places(Collection<String> ids) {
    return parId("MarketPlace", ids, r -> new Place(Db.str(r, "numeroPlace"), Db.str(r, "occupantId")));
  }

  public Map<String, Moto> motos(Collection<String> ids) {
    return parId("MotoRegistration", ids, r -> new Moto(Db.str(r, "matricule"), Db.str(r, "proprietaireId")));
  }
}
