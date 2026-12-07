package sn.kafountine.gestionmunicipale.modules.rapports;

import java.time.Instant;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import org.springframework.stereotype.Repository;
import sn.kafountine.gestionmunicipale.shared.persistence.Db;

/** Implémentation JDBC de {@link RapportRepository}. */
@Repository
public class JdbcRapportRepository implements RapportRepository {
  private final Db db;

  public JdbcRapportRepository(Db db) {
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

  @Override
  public List<Ticket> tickets(int year) {
    return annee("Transaction", year).stream().map(r -> new Ticket(Db.str(r, "id"), dateOuCreation(r, "date"), Db.str(r, "contribuableId"),
        Db.str(r, "categorie"), Db.str(r, "service"), Db.num(r, "montant"))).toList();
  }

  @Override
  public List<Demande> demandesEtatCivil(int year) {
    return annee("EtatCivilRequest", year).stream().map(r -> new Demande(Db.str(r, "id"), Db.date(r, "createdAt"), Db.str(r, "contribuableId"),
        Db.str(r, "typeDocument"), Db.num(r, "montant"))).toList();
  }

  @Override
  public List<Demande> dossiersUrbanisme(int year) {
    return annee("UrbanismeCase", year).stream().map(r -> new Demande(Db.str(r, "id"), Db.date(r, "createdAt"), Db.str(r, "contribuableId"),
        Db.str(r, "type"), Db.num(r, "montant"))).toList();
  }

  @Override
  public List<Paiement> paiementsMarche(int year) {
    return annee("MarketPayment", year).stream()
        .map(r -> new Paiement(Db.str(r, "id"), dateOuCreation(r, "datePaiement"), Db.str(r, "placeId"), Db.num(r, "montant"))).toList();
  }

  @Override
  public List<Paiement> paiementsMotos(int year) {
    return annee("MotoPayment", year).stream()
        .map(r -> new Paiement(Db.str(r, "id"), dateOuCreation(r, "datePaiement"), Db.str(r, "motoId"), Db.num(r, "montant"))).toList();
  }

  @Override
  public List<DemandeBudget> demandesBudget(int year) {
    return annee("BudgetRequest", year).stream().map(r -> new DemandeBudget(Db.str(r, "id"), Db.date(r, "createdAt"), Db.str(r, "service"),
        Db.num(r, "montant"), Db.str(r, "motif"), Db.str(r, "description"))).toList();
  }

  @Override
  public List<Formation> formations(int year) {
    return annee("TrainingProgram", year).stream().map(r -> new Formation(Db.str(r, "id"), Db.date(r, "createdAt"), Db.str(r, "responsable"),
        Db.num(r, "budget"), Db.str(r, "domaine"))).toList();
  }

  @Override
  public List<Jeune> jeunes(int year) {
    return annee("YouthProfile", year).stream()
        .map(r -> new Jeune(Db.str(r, "id"), Db.date(r, "createdAt"), new Personne(Db.str(r, "prenom"), Db.str(r, "nom")))).toList();
  }

  @Override
  public Map<String, Personne> contribuables(Collection<String> ids) {
    return parId("Contribuable", ids, r -> new Personne(Db.str(r, "prenom"), Db.str(r, "nom")));
  }

  @Override
  public Map<String, Place> places(Collection<String> ids) {
    return parId("MarketPlace", ids, r -> new Place(Db.str(r, "numeroPlace"), Db.str(r, "occupantId")));
  }

  @Override
  public Map<String, Moto> motos(Collection<String> ids) {
    return parId("MotoRegistration", ids, r -> new Moto(Db.str(r, "matricule"), Db.str(r, "proprietaireId")));
  }
}
