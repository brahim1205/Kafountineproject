package sn.kafountine.gestionmunicipale.modules.recouvrement;

import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Repository;
import sn.kafountine.gestionmunicipale.shared.persistence.Db;

/** Requêtes de recouvrement : motos et loyers impayés, paiements d'un contribuable tous modules confondus. */
@Repository
public class RecouvrementRepository {
  private static final String MOTOS_DUES = """
      SELECT m."id", m."matricule", m."prochainPaiement", m."enRetard", m."proprietaireId", c."nom", c."prenom", c."telephone"
      FROM "MotoRegistration" m INNER JOIN "Contribuable" c ON c."id" = m."proprietaireId"
      WHERE m."statut" = 'ACTIVE' AND (m."enRetard" = true OR m."prochainPaiement" < CURRENT_TIMESTAMP)
      """;
  private static final String MARCHE_DU = """
      SELECT mp."id", mp."montant", mp."periode", p."numeroPlace", p."occupantId", c."nom", c."prenom", COALESCE(c."telephone", p."telephone") AS "telephone"
      FROM "MarketPayment" mp INNER JOIN "MarketPlace" p ON p."id" = mp."placeId" LEFT JOIN "Contribuable" c ON c."id" = p."occupantId"
      WHERE mp."statut" NOT IN ('PAYE', 'ANNULE')
      """;

  private final Db db;

  public RecouvrementRepository(Db db) {
    this.db = db;
  }

  /** Motos actives en retard, de l'échéance la plus ancienne à la plus récente ; d'un seul propriétaire si donné. */
  public List<Map<String, Object>> motosDues(String proprietaireId, int limit) {
    String filtre = proprietaireId == null ? "" : " AND m.\"proprietaireId\" = :id";
    return db.list(MOTOS_DUES + filtre + " ORDER BY m.\"prochainPaiement\" ASC NULLS LAST LIMIT :limit", Db.params("id", proprietaireId, "limit", limit));
  }

  /** Loyers de marché non payés, du plus ancien au plus récent ; d'un seul occupant si donné. */
  public List<Map<String, Object>> loyersDus(String occupantId, int limit) {
    String filtre = occupantId == null ? "" : " AND p.\"occupantId\" = :id";
    return db.list(MARCHE_DU + filtre + " ORDER BY mp.\"createdAt\" ASC LIMIT :limit", Db.params("id", occupantId, "limit", limit));
  }

  public Map<String, Object> contribuable(String id) {
    return db.one("SELECT \"id\", \"nin\", \"nom\", \"prenom\", \"telephone\", \"adresse\", \"typeContribuable\" FROM \"Contribuable\" WHERE \"id\" = :id",
        Db.params("id", id));
  }

  /**
   * Paiements de l'année d'un contribuable (tickets, motos, marché, urbanisme et, si autorisé, état civil),
   * du plus récent au plus ancien.
   */
  public List<Map<String, Object>> paiements(String id, int year, boolean avecEtatCivil) {
    String tickets = "SELECT 'Tickets' AS source, t.\"numero\" AS numero, t.\"service\" AS libelle, t.\"montant\", t.\"createdAt\" AS d FROM \"Transaction\" t"
        + " WHERE t.\"contribuableId\" = :id AND t.\"year\" = :year AND t.\"statut\" = 'PAYE'"
        + (avecEtatCivil ? "" : " AND t.\"categorie\" !~* '^[eé]tat[ _-]?civil'");
    String motos = " UNION ALL SELECT 'Motos', COALESCE(mp.\"numeroRecu\", mp.\"id\"), mp.\"type\" || ' ' || m.\"matricule\", mp.\"montant\", COALESCE(mp.\"datePaiement\", mp.\"createdAt\")"
        + " FROM \"MotoPayment\" mp INNER JOIN \"MotoRegistration\" m ON m.\"id\" = mp.\"motoId\" WHERE m.\"proprietaireId\" = :id AND mp.\"year\" = :year AND mp.\"statut\" = 'PAYE'";
    String marche = " UNION ALL SELECT 'Marché', COALESCE(mp.\"numeroRecu\", mp.\"reference\", mp.\"id\"), 'Place ' || p.\"numeroPlace\" || ' - ' || mp.\"periode\", mp.\"montant\", COALESCE(mp.\"datePaiement\", mp.\"createdAt\")"
        + " FROM \"MarketPayment\" mp INNER JOIN \"MarketPlace\" p ON p.\"id\" = mp.\"placeId\" WHERE p.\"occupantId\" = :id AND mp.\"year\" = :year AND mp.\"statut\" = 'PAYE'";
    String urbanisme = " UNION ALL SELECT 'Urbanisme', \"numero\", \"type\", \"montant\", COALESCE(\"encaisseLe\", \"createdAt\") FROM \"UrbanismeCase\" WHERE \"contribuableId\" = :id AND \"year\" = :year AND \"statut\" = 'VALIDE'";
    String civil = !avecEtatCivil ? "" : " UNION ALL SELECT 'État civil', \"numero\", \"typeDocument\", \"montant\", COALESCE(\"encaisseLe\", \"createdAt\") FROM \"EtatCivilRequest\" WHERE \"contribuableId\" = :id AND \"year\" = :year AND \"statut\" IN ('DELIVREE', 'VALIDE')";
    return db.list(tickets + motos + marche + urbanisme + civil + " ORDER BY 5 DESC", Db.params("id", id, "year", year));
  }
}
