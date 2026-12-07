package sn.kafountine.gestionmunicipale.modules.motos;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.stereotype.Repository;
import sn.kafountine.gestionmunicipale.shared.persistence.Db;
import sn.kafountine.gestionmunicipale.shared.persistence.Sql;

/** Implémentation JDBC de {@link MotoRepository}. */
@Repository
public class JdbcMotoRepository implements MotoRepository {
  /** Filtre SQL (alias m) qui écarte les motos retirées ; repris par le tableau de bord. */
  public static final String VISIBLE = "m.\"statut\" <> '" + STATUT_SUPPRIMEE + "'";

  private static final String SELECT_MOTO = """
      SELECT m.*, p."nom" AS "proprietaireNom", p."prenom" AS "proprietairePrenom", p."nin" AS "proprietaireNin", p."telephone" AS "proprietaireTelephone",
             d."nom" AS "conducteurNom", d."prenom" AS "conducteurPrenom", d."nin" AS "conducteurNin", d."telephone" AS "conducteurTelephone"
      FROM "MotoRegistration" m
      INNER JOIN "Contribuable" p ON p."id" = m."proprietaireId"
      LEFT JOIN "Contribuable" d ON d."id" = m."conducteurId"
      """;

  private static final String RETARD = "(m.\"enRetard\" OR m.\"prochainPaiement\" < CURRENT_TIMESTAMP)";

  private static final String COLONNES = "\"matricule\", \"marque\", \"modele\", \"annee\", \"couleur\", \"proprietaireId\", \"conducteurId\", \"permis\", \"statut\","
      + " \"photo\", \"enRetard\", \"montantPenalite\", \"prochainPaiement\", \"dernierPaiement\", \"year\"";

  private final Db db;

  public JdbcMotoRepository(Db db) {
    this.db = db;
  }

  // --- Fiches ------------------------------------------------------------------------------------

  private String idOu(String colonne, String valeur) {
    Map<String, Object> row = db.one("SELECT \"id\" FROM \"MotoRegistration\" WHERE \"" + colonne + "\" = :value LIMIT 1", Db.params("value", valeur));
    return row == null ? null : Db.str(row, "id");
  }

  @Override
  public String idParMatricule(String matricule) {
    return idOu("matricule", matricule);
  }

  @Override
  public String idParPermis(String permis) {
    return idOu("permis", permis);
  }

  @Override
  public boolean existe(String id) {
    return idOu("id", id) != null;
  }

  @Override
  public MotoFiche parId(String id) {
    return MotoFiche.depuis(db.one(SELECT_MOTO + " WHERE m.\"id\" = :id LIMIT 1", Db.params("id", id)));
  }

  @Override
  public List<MotoFiche> annee(int year) {
    return db.list(SELECT_MOTO + " WHERE m.\"year\" = :year AND " + VISIBLE + " ORDER BY m.\"createdAt\" DESC", Db.params("year", year)).stream()
        .map(MotoFiche::depuis).toList();
  }

  /** Filtre de la liste paginée ; `etat` vaut « retard », « ajour » ou rien. */
  private static String where(String search, String etat, MapSqlParameterSource params) {
    StringBuilder where = new StringBuilder(" WHERE m.\"year\" = :year AND " + VISIBLE);
    if (!search.isEmpty()) {
      where.append(" AND (m.\"matricule\" ILIKE :like OR m.\"marque\" ILIKE :like OR m.\"modele\" ILIKE :like OR m.\"permis\" ILIKE :like")
          .append(" OR p.\"nom\" ILIKE :like OR p.\"prenom\" ILIKE :like OR d.\"nom\" ILIKE :like OR d.\"prenom\" ILIKE :like)");
      params.addValue("like", Sql.contient(search));
    }
    if ("retard".equals(etat)) where.append(" AND ").append(RETARD);
    if ("ajour".equals(etat)) where.append(" AND NOT ").append(RETARD);
    return where.toString();
  }

  @Override
  public List<MotoFiche> page(int year, String search, String etat, int limit, long offset) {
    MapSqlParameterSource params = Db.params("year", year, "limit", limit, "offset", offset);
    String ordre = "retard".equals(etat) ? " ORDER BY m.\"prochainPaiement\" ASC NULLS FIRST, m.\"id\" ASC"
        : " ORDER BY m.\"createdAt\" DESC, m.\"id\" DESC";
    return db.list(SELECT_MOTO + where(search, etat, params) + ordre + " LIMIT :limit OFFSET :offset", params).stream().map(MotoFiche::depuis).toList();
  }

  @Override
  public long compter(int year, String search, String etat) {
    MapSqlParameterSource params = Db.params("year", year);
    return db.count("SELECT COUNT(*) FROM \"MotoRegistration\" m INNER JOIN \"Contribuable\" p ON p.\"id\" = m.\"proprietaireId\" LEFT JOIN \"Contribuable\" d ON d.\"id\" = m.\"conducteurId\""
        + where(search, etat, params), params);
  }

  private static MapSqlParameterSource ficheParams(String id, Fiche f) {
    return Db.params("id", id, "matricule", f.matricule(), "marque", f.marque(), "modele", f.modele(), "annee", f.annee(), "couleur", f.couleur(),
        "proprietaireId", f.proprietaireId(), "conducteurId", f.conducteurId(), "permis", f.permis(), "statut", f.statut(), "photo", f.photo(),
        "enRetard", f.enRetard(), "montantPenalite", f.montantPenalite(), "prochainPaiement", f.prochainPaiement(),
        "dernierPaiement", f.dernierPaiement(), "year", f.year());
  }

  @Override
  public MotoFiche inserer(String id, Fiche f) {
    return MotoFiche.depuis(db.one("INSERT INTO \"MotoRegistration\" (\"id\", " + COLONNES + ", \"createdAt\", \"updatedAt\")"
        + " VALUES (:id, :matricule, :marque, :modele, :annee, :couleur, :proprietaireId, :conducteurId, :permis, :statut, :photo, :enRetard,"
        + " :montantPenalite, :prochainPaiement, :dernierPaiement, :year, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP) RETURNING *", ficheParams(id, f)));
  }

  @Override
  public MotoFiche modifier(String id, Fiche f) {
    return MotoFiche.depuis(db.one("UPDATE \"MotoRegistration\" SET \"matricule\" = :matricule, \"marque\" = :marque, \"modele\" = :modele, \"annee\" = :annee,"
        + " \"couleur\" = :couleur, \"proprietaireId\" = :proprietaireId, \"conducteurId\" = :conducteurId, \"permis\" = :permis, \"statut\" = :statut,"
        + " \"photo\" = :photo, \"enRetard\" = :enRetard, \"montantPenalite\" = :montantPenalite, \"prochainPaiement\" = :prochainPaiement,"
        + " \"dernierPaiement\" = :dernierPaiement, \"year\" = :year, \"updatedAt\" = CURRENT_TIMESTAMP WHERE \"id\" = :id RETURNING *", ficheParams(id, f)));
  }

  @Override
  public void tracerChangement(Changement c) {
    db.update("""
        INSERT INTO "MotoHolderChange" ("id", "motoId", "role", "ancienId", "ancienNom", "nouveauId", "nouveauNom", "motif", "parId", "parNom")
        VALUES (:id, :motoId, :role, :ancienId, :ancienNom, :nouveauId, :nouveauNom, :motif, :parId, :parNom)
        """, Db.params("id", Db.uuid(), "motoId", c.motoId(), "role", c.role(), "ancienId", c.ancienId(), "ancienNom", c.ancienNom(),
        "nouveauId", c.nouveauId(), "nouveauNom", c.nouveauNom(), "motif", c.motif(), "parId", c.parId(), "parNom", c.parNom()));
  }

  @Override
  public List<ChangementTrace> historique(String motoId) {
    return db.list("SELECT * FROM \"MotoHolderChange\" WHERE \"motoId\" = :id ORDER BY \"createdAt\" DESC", Db.params("id", motoId)).stream()
        .map(r -> new ChangementTrace(Db.str(r, "id"), Db.str(r, "role"), Db.str(r, "ancienNom"), Db.str(r, "nouveauNom"), Db.str(r, "motif"),
            Db.str(r, "parNom"), Db.date(r, "createdAt")))
        .toList();
  }

  @Override
  public MotoFiche verrouiller(String id) {
    return MotoFiche.depuis(db.one("SELECT * FROM \"MotoRegistration\" WHERE \"id\" = :id FOR UPDATE", Db.params("id", id)));
  }

  @Override
  public void avancerEcheance(String motoId, Instant datePaiement, Instant prochain) {
    db.update("""
        UPDATE "MotoRegistration" SET "enRetard" = false, "dernierPaiement" = :datePaiement, "prochainPaiement" = :prochain, "updatedAt" = CURRENT_TIMESTAMP
        WHERE "id" = :id
        """, Db.params("id", motoId, "datePaiement", datePaiement, "prochain", prochain));
  }

  @Override
  public void reculerEcheance(String motoId, Instant prochain, Object dernier) {
    db.update("UPDATE \"MotoRegistration\" SET \"prochainPaiement\" = :prochain, \"dernierPaiement\" = :dernier, \"updatedAt\" = CURRENT_TIMESTAMP WHERE \"id\" = :id",
        Db.params("id", motoId, "prochain", prochain, "dernier", dernier));
  }

  @Override
  public void retirer(String motoId) {
    db.update("UPDATE \"MotoRegistration\" SET \"statut\" = :statut, \"enRetard\" = false, \"updatedAt\" = CURRENT_TIMESTAMP WHERE \"id\" = :id",
        Db.params("statut", STATUT_SUPPRIMEE, "id", motoId));
  }

  @Override
  public void supprimer(String motoId) {
    db.update("DELETE FROM \"MotoRegistration\" WHERE \"id\" = :id", Db.params("id", motoId));
  }

  @Override
  public List<Echeance> fichesPourStatistiques(int year) {
    return db.list("SELECT \"enRetard\", \"statut\", \"prochainPaiement\" FROM \"MotoRegistration\" m WHERE \"year\" = :year AND " + VISIBLE, Db.params("year", year))
        .stream().map(r -> new Echeance(Boolean.TRUE.equals(r.get("enRetard")), Db.date(r, "prochainPaiement"))).toList();
  }

  @Override
  public List<Encaisse> paiementsPayes(int year) {
    return db.list("SELECT \"montant\", \"datePaiement\" FROM \"MotoPayment\" WHERE \"year\" = :year AND \"statut\" = 'PAYE'", Db.params("year", year))
        .stream().map(r -> new Encaisse(Db.num(r, "montant"), Db.date(r, "datePaiement"))).toList();
  }

  @Override
  public long compterPaiements(int year) {
    return db.count("SELECT COUNT(*) FROM \"MotoPayment\" WHERE \"year\" = :year", Db.params("year", year));
  }

  @Override
  public long compterPaiementsDeLaMoto(String motoId) {
    return db.count("SELECT COUNT(*) FROM \"MotoPayment\" WHERE \"motoId\" = :id", Db.params("id", motoId));
  }

  @Override
  public List<PaiementMoto> paiements(int year, Integer limit, Long offset) {
    return db.list("""
        SELECT mp.*, m."matricule", m."marque", m."modele", m."annee", m."couleur", m."proprietaireId", m."conducteurId", m."permis",
               m."statut" AS "motoStatut", m."photo", m."enRetard", m."montantPenalite", m."prochainPaiement", m."dernierPaiement",
               p."nom" AS "proprietaireNom", p."prenom" AS "proprietairePrenom", p."nin" AS "proprietaireNin", p."telephone" AS "proprietaireTelephone",
               d."nom" AS "conducteurNom", d."prenom" AS "conducteurPrenom", d."nin" AS "conducteurNin", d."telephone" AS "conducteurTelephone"
        FROM "MotoPayment" mp
        INNER JOIN "MotoRegistration" m ON m."id" = mp."motoId"
        INNER JOIN "Contribuable" p ON p."id" = m."proprietaireId"
        LEFT JOIN "Contribuable" d ON d."id" = m."conducteurId"
        WHERE mp."year" = :year
        ORDER BY COALESCE(mp."datePaiement", mp."createdAt") DESC, mp."id" DESC
        """ + (limit == null ? "" : " LIMIT :limit OFFSET :offset"),
        limit == null ? Db.params("year", year) : Db.params("year", year, "limit", limit, "offset", offset)).stream().map(PaiementMoto::avecMoto).toList();
  }

  @Override
  public PaiementMoto insererPaiement(Paiement p) {
    return PaiementMoto.depuis(db.one("""
        INSERT INTO "MotoPayment" ("id", "motoId", "type", "montant", "reference", "statut", "datePaiement", "mois", "numeroRecu", "agent", "year", "agentId", "modePaiement", "createdAt", "updatedAt")
        VALUES (:id, :motoId, :type, :montant, :reference, 'PAYE', :datePaiement, :mois, :numeroRecu, :agent, :year, :agentId, :modePaiement, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
        RETURNING *
        """, Db.params("id", Db.uuid(), "motoId", p.motoId(), "type", p.type(), "montant", p.montant(), "reference", p.reference(),
        "datePaiement", p.datePaiement(), "mois", p.mois(), "numeroRecu", p.numeroRecu(), "agent", p.agent(), "year", p.year(),
        "agentId", p.agentId(), "modePaiement", p.modePaiement())));
  }

  @Override
  public PaiementMoto verrouillerPaiement(String id) {
    return PaiementMoto.depuis(db.one("SELECT * FROM \"MotoPayment\" WHERE \"id\" = :id FOR UPDATE", Db.params("id", id)));
  }

  @Override
  public List<Cotisation> deuxDernieresCotisations(String motoId) {
    return db.list("""
        SELECT "id", "datePaiement" FROM "MotoPayment" WHERE "motoId" = :id AND "type" = 'COTISATION' AND "statut" = 'PAYE'
        ORDER BY COALESCE("datePaiement", "createdAt") DESC, "createdAt" DESC LIMIT 2
        """, Db.params("id", motoId)).stream().map(r -> new Cotisation(Db.str(r, "id"), Db.date(r, "datePaiement"))).toList();
  }

  @Override
  public void annulerPaiement(String id) {
    db.update("UPDATE \"MotoPayment\" SET \"statut\" = 'ANNULE', \"updatedAt\" = CURRENT_TIMESTAMP WHERE \"id\" = :id", Db.params("id", id));
  }
}
