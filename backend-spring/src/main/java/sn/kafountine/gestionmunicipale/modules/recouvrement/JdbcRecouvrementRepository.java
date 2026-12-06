package sn.kafountine.gestionmunicipale.modules.recouvrement;

import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Repository;
import sn.kafountine.gestionmunicipale.shared.persistence.Db;

/** Implémentation JDBC de {@link RecouvrementRepository}. */
@Repository
public class JdbcRecouvrementRepository implements RecouvrementRepository {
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

  public JdbcRecouvrementRepository(Db db) {
    this.db = db;
  }

  @Override
  public List<MotoDue> motosDues(String proprietaireId, int limit) {
    String filtre = proprietaireId == null ? "" : " AND m.\"proprietaireId\" = :id";
    return db.list(MOTOS_DUES + filtre + " ORDER BY m.\"prochainPaiement\" ASC NULLS LAST LIMIT :limit", Db.params("id", proprietaireId, "limit", limit)).stream()
        .map(r -> new MotoDue(Db.str(r, "id"), Db.str(r, "matricule"), Db.date(r, "prochainPaiement"), Boolean.TRUE.equals(r.get("enRetard")),
            Db.str(r, "proprietaireId"), Db.str(r, "nom"), Db.str(r, "prenom"), Db.str(r, "telephone")))
        .toList();
  }

  @Override
  public List<LoyerDu> loyersDus(String occupantId, int limit) {
    String filtre = occupantId == null ? "" : " AND p.\"occupantId\" = :id";
    return db.list(MARCHE_DU + filtre + " ORDER BY mp.\"createdAt\" ASC LIMIT :limit", Db.params("id", occupantId, "limit", limit)).stream()
        .map(r -> new LoyerDu(Db.str(r, "id"), Db.num(r, "montant"), Db.str(r, "periode"), Db.str(r, "numeroPlace"), Db.str(r, "occupantId"),
            Db.str(r, "nom"), Db.str(r, "prenom"), Db.str(r, "telephone")))
        .toList();
  }

  @Override
  public Fiche contribuable(String id) {
    Map<String, Object> r = db.one("SELECT \"id\", \"nin\", \"nom\", \"prenom\", \"telephone\", \"adresse\", \"typeContribuable\" FROM \"Contribuable\" WHERE \"id\" = :id",
        Db.params("id", id));
    return r == null ? null : new Fiche(Db.str(r, "id"), Db.str(r, "nin"), Db.str(r, "nom"), Db.str(r, "prenom"), Db.str(r, "telephone"),
        Db.str(r, "adresse"), Db.str(r, "typeContribuable"));
  }

  @Override
  public List<Paiement> paiements(String id, int year, boolean avecEtatCivil) {
    String tickets = "SELECT 'Tickets' AS source, t.\"numero\" AS numero, t.\"service\" AS libelle, t.\"montant\", t.\"createdAt\" AS d FROM \"Transaction\" t"
        + " WHERE t.\"contribuableId\" = :id AND t.\"year\" = :year AND t.\"statut\" = 'PAYE'"
        + (avecEtatCivil ? "" : " AND t.\"categorie\" !~* '^[eé]tat[ _-]?civil'");
    String motos = " UNION ALL SELECT 'Motos', COALESCE(mp.\"numeroRecu\", mp.\"id\"), mp.\"type\" || ' ' || m.\"matricule\", mp.\"montant\", COALESCE(mp.\"datePaiement\", mp.\"createdAt\")"
        + " FROM \"MotoPayment\" mp INNER JOIN \"MotoRegistration\" m ON m.\"id\" = mp.\"motoId\" WHERE m.\"proprietaireId\" = :id AND mp.\"year\" = :year AND mp.\"statut\" = 'PAYE'";
    String marche = " UNION ALL SELECT 'Marché', COALESCE(mp.\"numeroRecu\", mp.\"reference\", mp.\"id\"), 'Place ' || p.\"numeroPlace\" || ' - ' || mp.\"periode\", mp.\"montant\", COALESCE(mp.\"datePaiement\", mp.\"createdAt\")"
        + " FROM \"MarketPayment\" mp INNER JOIN \"MarketPlace\" p ON p.\"id\" = mp.\"placeId\" WHERE p.\"occupantId\" = :id AND mp.\"year\" = :year AND mp.\"statut\" = 'PAYE'";
    String urbanisme = " UNION ALL SELECT 'Urbanisme', \"numero\", \"type\", \"montant\", COALESCE(\"encaisseLe\", \"createdAt\") FROM \"UrbanismeCase\" WHERE \"contribuableId\" = :id AND \"year\" = :year AND \"statut\" = 'VALIDE'";
    String civil = !avecEtatCivil ? "" : " UNION ALL SELECT 'État civil', \"numero\", \"typeDocument\", \"montant\", COALESCE(\"encaisseLe\", \"createdAt\") FROM \"EtatCivilRequest\" WHERE \"contribuableId\" = :id AND \"year\" = :year AND \"statut\" IN ('DELIVREE', 'VALIDE')";
    return db.list(tickets + motos + marche + urbanisme + civil + " ORDER BY 5 DESC", Db.params("id", id, "year", year)).stream()
        .map(r -> new Paiement(Db.str(r, "source"), Db.str(r, "numero"), Db.str(r, "libelle"), Db.num(r, "montant"), Db.date(r, "d"))).toList();
  }
}
