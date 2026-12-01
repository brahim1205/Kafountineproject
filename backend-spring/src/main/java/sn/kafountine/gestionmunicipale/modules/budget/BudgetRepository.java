package sn.kafountine.gestionmunicipale.modules.budget;

import java.util.List;
import org.springframework.stereotype.Repository;
import sn.kafountine.gestionmunicipale.shared.persistence.Db;

/** Accès SQL aux lignes budgétaires ("BudgetLine") et aux demandes de dépense ("BudgetRequest"). */
@Repository
public class BudgetRepository {
  private static final String LINE_COLUMNS = "\"id\", \"code\", \"libelle\", \"description\", \"prevu\"::float8 AS \"prevu\", \"depense\"::float8 AS \"depense\", \"year\", \"createdAt\", \"updatedAt\"";
  private static final String REQUEST_COLUMNS = "\"id\", \"service\", \"description\", \"montant\"::float8 AS \"montant\", \"statut\", \"motif\", \"year\", \"requestedById\", \"approvedById\", \"createdAt\", \"updatedAt\"";

  public record Ligne(String code, Object libelle, Object description, double prevu, double depense, int year) {}

  public record Demande(Object service, Object description, double montant, String statut, Object motif, Object approvedById) {}

  private final Db db;

  public BudgetRepository(Db db) {
    this.db = db;
  }

  public List<BudgetVues.Ligne> lignes(int year) {
    return db.list("SELECT " + LINE_COLUMNS + " FROM \"BudgetLine\" WHERE \"year\" = :year ORDER BY \"code\" ASC, \"libelle\" ASC", Db.params("year", year)).stream().map(BudgetVues.Ligne::depuis).toList();
  }

  public BudgetVues.Ligne ligne(String id) {
    return BudgetVues.Ligne.depuis(db.one("SELECT " + LINE_COLUMNS + " FROM \"BudgetLine\" WHERE \"id\" = :id LIMIT 1", Db.params("id", id)));
  }

  public BudgetVues.Ligne ligneParCode(String code, int year) {
    return BudgetVues.Ligne.depuis(db.one("SELECT " + LINE_COLUMNS + " FROM \"BudgetLine\" WHERE \"code\" = :code AND \"year\" = :year LIMIT 1", Db.params("code", code, "year", year)));
  }

  public BudgetVues.Ligne insererLigne(String id, Ligne l) {
    return BudgetVues.Ligne.depuis(db.one("INSERT INTO \"BudgetLine\" (\"id\", \"code\", \"libelle\", \"description\", \"prevu\", \"depense\", \"year\", \"createdAt\", \"updatedAt\")"
        + " VALUES (:id, :code, :libelle, :description, :prevu, :depense, :year, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP) RETURNING " + LINE_COLUMNS,
        Db.params("id", id, "code", l.code(), "libelle", l.libelle(), "description", l.description(), "prevu", l.prevu(), "depense", l.depense(), "year", l.year())));
  }

  public BudgetVues.Ligne modifierLigne(String id, Ligne l) {
    return BudgetVues.Ligne.depuis(db.one("UPDATE \"BudgetLine\" SET \"code\" = :code, \"libelle\" = :libelle, \"description\" = :description, \"prevu\" = :prevu,"
        + " \"depense\" = :depense, \"year\" = :year, \"updatedAt\" = CURRENT_TIMESTAMP WHERE \"id\" = :id RETURNING " + LINE_COLUMNS,
        Db.params("id", id, "code", l.code(), "libelle", l.libelle(), "description", l.description(), "prevu", l.prevu(), "depense", l.depense(), "year", l.year())));
  }

  public void supprimerLigne(String id) {
    db.update("DELETE FROM \"BudgetLine\" WHERE \"id\" = :id", Db.params("id", id));
  }

  public List<BudgetVues.Demande> demandes(int year) {
    return db.list("SELECT " + REQUEST_COLUMNS + " FROM \"BudgetRequest\" WHERE \"year\" = :year ORDER BY \"createdAt\" DESC", Db.params("year", year)).stream().map(BudgetVues.Demande::depuis).toList();
  }

  public BudgetVues.Demande demande(String id) {
    return BudgetVues.Demande.depuis(db.one("SELECT " + REQUEST_COLUMNS + " FROM \"BudgetRequest\" WHERE \"id\" = :id LIMIT 1", Db.params("id", id)));
  }

  /** Nouvelle demande, toujours en attente de décision. */
  public BudgetVues.Demande insererDemande(String id, String service, String description, double montant, int year, String requestedById) {
    return BudgetVues.Demande.depuis(db.one("INSERT INTO \"BudgetRequest\" (\"id\", \"service\", \"description\", \"montant\", \"statut\", \"motif\", \"year\", \"requestedById\","
        + " \"approvedById\", \"createdAt\", \"updatedAt\") VALUES (:id, :service, :description, :montant, 'EN_ATTENTE', NULL, :year, :requestedById, NULL,"
        + " CURRENT_TIMESTAMP, CURRENT_TIMESTAMP) RETURNING " + REQUEST_COLUMNS,
        Db.params("id", id, "service", service, "description", description, "montant", montant, "year", year, "requestedById", requestedById)));
  }

  public BudgetVues.Demande modifierDemande(String id, Demande d) {
    return BudgetVues.Demande.depuis(db.one("UPDATE \"BudgetRequest\" SET \"service\" = :service, \"description\" = :description, \"montant\" = :montant,"
        + " \"statut\" = :statut, \"motif\" = :motif, \"approvedById\" = :approvedById, \"updatedAt\" = CURRENT_TIMESTAMP WHERE \"id\" = :id RETURNING " + REQUEST_COLUMNS,
        Db.params("id", id, "service", d.service(), "description", d.description(), "montant", d.montant(), "statut", d.statut(), "motif", d.motif(),
            "approvedById", d.approvedById())));
  }
}
