package sn.kafountine.gestionmunicipale.modules.motos;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.stereotype.Repository;
import sn.kafountine.gestionmunicipale.shared.persistence.Db;
import sn.kafountine.gestionmunicipale.shared.persistence.Sql;

/** Accès SQL aux motos ("MotoRegistration"), à leurs paiements ("MotoPayment") et changements de titulaire. */
@Repository
public class MotoRepository {
  /** Statut d'une moto retirée qui a déjà des paiements : elle disparaît des listes, ses reçus restent. */
  public static final String STATUT_SUPPRIMEE = "SUPPRIMEE";
  /** Filtre SQL (alias m) qui écarte les motos retirées. */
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

  /** Valeurs d'une fiche moto à insérer ou à mettre à jour. */
  public record Fiche(Object matricule, Object marque, Object modele, Object annee, Object couleur, Object proprietaireId, Object conducteurId,
      Object permis, Object statut, Object photo, Object enRetard, Object montantPenalite, Object prochainPaiement, Object dernierPaiement, Object year) {}

  /** Changement de propriétaire ou de conducteur, gardé dans l'historique. */
  public record Changement(String motoId, String role, String ancienId, String ancienNom, String nouveauId, String nouveauNom, String motif,
      String parId, String parNom) {}

  /** Paiement encaissé (toujours PAYE). */
  public record Paiement(String motoId, String type, double montant, String reference, Instant datePaiement, String mois, String numeroRecu,
      String agent, int year, String agentId, String modePaiement) {}

  /** Échéance d'une moto, pour les statistiques. */
  public record Echeance(boolean enRetard, Instant prochainPaiement) {}

  /** Paiement encaissé, pour les statistiques. */
  public record Encaisse(double montant, Instant datePaiement) {}

  /** Cotisation payée, pour revenir à l'échéance précédente en cas d'annulation. */
  public record Cotisation(String id, Instant datePaiement) {}

  private final Db db;

  public MotoRepository(Db db) {
    this.db = db;
  }

  // --- Fiches ------------------------------------------------------------------------------------

  private String idOu(String colonne, String valeur) {
    Map<String, Object> row = db.one("SELECT \"id\" FROM \"MotoRegistration\" WHERE \"" + colonne + "\" = :value LIMIT 1", Db.params("value", valeur));
    return row == null ? null : Db.str(row, "id");
  }

  public String idParMatricule(String matricule) {
    return idOu("matricule", matricule);
  }

  public String idParPermis(String permis) {
    return idOu("permis", permis);
  }

  public boolean existe(String id) {
    return idOu("id", id) != null;
  }

  public MotoFiche parId(String id) {
    return MotoFiche.depuis(db.one(SELECT_MOTO + " WHERE m.\"id\" = :id LIMIT 1", Db.params("id", id)));
  }

  /** Motos visibles de l'année, plus récentes d'abord. */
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
      params.addValue("like", "%" + Sql.escapeLike(search) + "%");
    }
    if ("retard".equals(etat)) where.append(" AND ").append(RETARD);
    if ("ajour".equals(etat)) where.append(" AND NOT ").append(RETARD);
    return where.toString();
  }

  /** Page de motos ; les retards se lisent de l'échéance la plus dépassée à la plus récente. */
  public List<MotoFiche> page(int year, String search, String etat, int limit, long offset) {
    MapSqlParameterSource params = Db.params("year", year, "limit", limit, "offset", offset);
    String ordre = "retard".equals(etat) ? " ORDER BY m.\"prochainPaiement\" ASC NULLS FIRST, m.\"id\" ASC"
        : " ORDER BY m.\"createdAt\" DESC, m.\"id\" DESC";
    return db.list(SELECT_MOTO + where(search, etat, params) + ordre + " LIMIT :limit OFFSET :offset", params).stream().map(MotoFiche::depuis).toList();
  }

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

  /** Fiche insérée, sans les noms des titulaires. */
  public MotoFiche inserer(String id, Fiche f) {
    return MotoFiche.depuis(db.one("INSERT INTO \"MotoRegistration\" (\"id\", " + COLONNES + ", \"createdAt\", \"updatedAt\")"
        + " VALUES (:id, :matricule, :marque, :modele, :annee, :couleur, :proprietaireId, :conducteurId, :permis, :statut, :photo, :enRetard,"
        + " :montantPenalite, :prochainPaiement, :dernierPaiement, :year, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP) RETURNING *", ficheParams(id, f)));
  }

  /** Fiche modifiée, sans les noms des titulaires. */
  public MotoFiche modifier(String id, Fiche f) {
    return MotoFiche.depuis(db.one("UPDATE \"MotoRegistration\" SET \"matricule\" = :matricule, \"marque\" = :marque, \"modele\" = :modele, \"annee\" = :annee,"
        + " \"couleur\" = :couleur, \"proprietaireId\" = :proprietaireId, \"conducteurId\" = :conducteurId, \"permis\" = :permis, \"statut\" = :statut,"
        + " \"photo\" = :photo, \"enRetard\" = :enRetard, \"montantPenalite\" = :montantPenalite, \"prochainPaiement\" = :prochainPaiement,"
        + " \"dernierPaiement\" = :dernierPaiement, \"year\" = :year, \"updatedAt\" = CURRENT_TIMESTAMP WHERE \"id\" = :id RETURNING *", ficheParams(id, f)));
  }

  public void tracerChangement(Changement c) {
    db.update("""
        INSERT INTO "MotoHolderChange" ("id", "motoId", "role", "ancienId", "ancienNom", "nouveauId", "nouveauNom", "motif", "parId", "parNom")
        VALUES (:id, :motoId, :role, :ancienId, :ancienNom, :nouveauId, :nouveauNom, :motif, :parId, :parNom)
        """, Db.params("id", Db.uuid(), "motoId", c.motoId(), "role", c.role(), "ancienId", c.ancienId(), "ancienNom", c.ancienNom(),
        "nouveauId", c.nouveauId(), "nouveauNom", c.nouveauNom(), "motif", c.motif(), "parId", c.parId(), "parNom", c.parNom()));
  }

  /** Changement de titulaire tel qu'il est tracé, du plus récent au plus ancien. */
  public record ChangementTrace(String id, String role, String ancienNom, String nouveauNom, String motif, String parNom, Instant createdAt) {}

  public List<ChangementTrace> historique(String motoId) {
    return db.list("SELECT * FROM \"MotoHolderChange\" WHERE \"motoId\" = :id ORDER BY \"createdAt\" DESC", Db.params("id", motoId)).stream()
        .map(r -> new ChangementTrace(Db.str(r, "id"), Db.str(r, "role"), Db.str(r, "ancienNom"), Db.str(r, "nouveauNom"), Db.str(r, "motif"),
            Db.str(r, "parNom"), Db.date(r, "createdAt")))
        .toList();
  }

  /** Fiche verrouillée jusqu'à la fin de la transaction (FOR UPDATE), null si elle n'existe pas. */
  public MotoFiche verrouiller(String id) {
    return MotoFiche.depuis(db.one("SELECT * FROM \"MotoRegistration\" WHERE \"id\" = :id FOR UPDATE", Db.params("id", id)));
  }

  /** Après une cotisation : la moto est à jour jusqu'à la prochaine échéance. */
  public void avancerEcheance(String motoId, Instant datePaiement, Instant prochain) {
    db.update("""
        UPDATE "MotoRegistration" SET "enRetard" = false, "dernierPaiement" = :datePaiement, "prochainPaiement" = :prochain, "updatedAt" = CURRENT_TIMESTAMP
        WHERE "id" = :id
        """, Db.params("id", motoId, "datePaiement", datePaiement, "prochain", prochain));
  }

  /** Après l'annulation d'une cotisation : l'échéance et le dernier paiement reviennent en arrière. */
  public void reculerEcheance(String motoId, Instant prochain, Object dernier) {
    db.update("UPDATE \"MotoRegistration\" SET \"prochainPaiement\" = :prochain, \"dernierPaiement\" = :dernier, \"updatedAt\" = CURRENT_TIMESTAMP WHERE \"id\" = :id",
        Db.params("id", motoId, "prochain", prochain, "dernier", dernier));
  }

  /** Retire la moto des listes en gardant ses paiements. */
  public void retirer(String motoId) {
    db.update("UPDATE \"MotoRegistration\" SET \"statut\" = :statut, \"enRetard\" = false, \"updatedAt\" = CURRENT_TIMESTAMP WHERE \"id\" = :id",
        Db.params("statut", STATUT_SUPPRIMEE, "id", motoId));
  }

  public void supprimer(String motoId) {
    db.update("DELETE FROM \"MotoRegistration\" WHERE \"id\" = :id", Db.params("id", motoId));
  }

  /** Retard, statut et échéance des motos visibles de l'année. */
  public List<Echeance> fichesPourStatistiques(int year) {
    return db.list("SELECT \"enRetard\", \"statut\", \"prochainPaiement\" FROM \"MotoRegistration\" m WHERE \"year\" = :year AND " + VISIBLE, Db.params("year", year))
        .stream().map(r -> new Echeance(Boolean.TRUE.equals(r.get("enRetard")), Db.date(r, "prochainPaiement"))).toList();
  }

  // --- Paiements ---------------------------------------------------------------------------------

  /** Montant et date des paiements encaissés de l'année. */
  public List<Encaisse> paiementsPayes(int year) {
    return db.list("SELECT \"montant\", \"datePaiement\" FROM \"MotoPayment\" WHERE \"year\" = :year AND \"statut\" = 'PAYE'", Db.params("year", year))
        .stream().map(r -> new Encaisse(Db.num(r, "montant"), Db.date(r, "datePaiement"))).toList();
  }

  public long compterPaiements(int year) {
    return db.count("SELECT COUNT(*) FROM \"MotoPayment\" WHERE \"year\" = :year", Db.params("year", year));
  }

  public long compterPaiementsDeLaMoto(String motoId) {
    return db.count("SELECT COUNT(*) FROM \"MotoPayment\" WHERE \"motoId\" = :id", Db.params("id", motoId));
  }

  /** Paiements de l'année avec leur moto et ses titulaires, plus récents d'abord ; tous si limit est null. */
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

  /** Paiement inséré, sans sa moto. */
  public PaiementMoto insererPaiement(Paiement p) {
    return PaiementMoto.depuis(db.one("""
        INSERT INTO "MotoPayment" ("id", "motoId", "type", "montant", "reference", "statut", "datePaiement", "mois", "numeroRecu", "agent", "year", "agentId", "modePaiement", "createdAt", "updatedAt")
        VALUES (:id, :motoId, :type, :montant, :reference, 'PAYE', :datePaiement, :mois, :numeroRecu, :agent, :year, :agentId, :modePaiement, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
        RETURNING *
        """, Db.params("id", Db.uuid(), "motoId", p.motoId(), "type", p.type(), "montant", p.montant(), "reference", p.reference(),
        "datePaiement", p.datePaiement(), "mois", p.mois(), "numeroRecu", p.numeroRecu(), "agent", p.agent(), "year", p.year(),
        "agentId", p.agentId(), "modePaiement", p.modePaiement())));
  }

  /** Paiement verrouillé jusqu'à la fin de la transaction (FOR UPDATE), null s'il n'existe pas. */
  public PaiementMoto verrouillerPaiement(String id) {
    return PaiementMoto.depuis(db.one("SELECT * FROM \"MotoPayment\" WHERE \"id\" = :id FOR UPDATE", Db.params("id", id)));
  }

  /** Les deux dernières cotisations payées de la moto (id, datePaiement), la plus récente d'abord. */
  public List<Cotisation> deuxDernieresCotisations(String motoId) {
    return db.list("""
        SELECT "id", "datePaiement" FROM "MotoPayment" WHERE "motoId" = :id AND "type" = 'COTISATION' AND "statut" = 'PAYE'
        ORDER BY COALESCE("datePaiement", "createdAt") DESC, "createdAt" DESC LIMIT 2
        """, Db.params("id", motoId)).stream().map(r -> new Cotisation(Db.str(r, "id"), Db.date(r, "datePaiement"))).toList();
  }

  public void annulerPaiement(String id) {
    db.update("UPDATE \"MotoPayment\" SET \"statut\" = 'ANNULE', \"updatedAt\" = CURRENT_TIMESTAMP WHERE \"id\" = :id", Db.params("id", id));
  }
}
