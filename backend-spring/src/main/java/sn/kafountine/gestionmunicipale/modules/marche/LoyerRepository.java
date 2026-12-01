package sn.kafountine.gestionmunicipale.modules.marche;

import java.util.List;
import org.springframework.stereotype.Repository;
import sn.kafountine.gestionmunicipale.shared.persistence.Db;

/** Accès SQL à la génération des loyers dus du marché. */
@Repository
public class LoyerRepository {
  private final Db db;

  public LoyerRepository(Db db) {
    this.db = db;
  }

  /** Verrou de transaction : une seule génération à la fois, même sur plusieurs instances. */
  public void verrouiller(long verrou) {
    db.one("SELECT pg_advisory_xact_lock(:verrou)::text AS ok", Db.params("verrou", verrou));
  }

  /** Place occupée à louer : son tarif par période (mois, trimestre…). */
  public record PlaceALouer(String id, String periode, double tarif) {}

  /** Places occupées à tarif positif de l'année (une seule si placeId est donné). */
  public List<PlaceALouer> placesALouer(int year, String placeId) {
    StringBuilder sql = new StringBuilder("""
        SELECT "id", "periode", "tarif" FROM "MarketPlace"
        WHERE "year" = :year AND "statut" = 'OCCUPEE' AND "occupantId" IS NOT NULL AND "tarif" > 0
        """);
    var params = Db.params("year", year);
    if (placeId != null) {
      sql.append(" AND \"id\" = :id");
      params.addValue("id", placeId);
    }
    return db.list(sql.toString(), params).stream()
        .map(r -> new PlaceALouer(Db.str(r, "id"), Db.str(r, "periode"), Db.num(r, "tarif"))).toList();
  }

  /**
   * Crée le loyer en attente de la période, sauf s'il existe déjà un paiement non annulé portant ce
   * libellé ou le mois seul. Renvoie 1 si un loyer a été créé, 0 sinon.
   */
  public int creerLoyerSiAbsent(String placeId, double montant, String libelle, String moisSeul, int year) {
    return db.update("""
        INSERT INTO "MarketPayment" ("id", "placeId", "montant", "periode", "statut", "year", "createdAt", "updatedAt")
        SELECT :id, :placeId, :montant, :libelle, 'EN_ATTENTE', :year, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
        WHERE NOT EXISTS (
          SELECT 1 FROM "MarketPayment" WHERE "placeId" = :placeId AND "year" = :year AND "statut" <> 'ANNULE'
            AND LOWER("periode") IN (LOWER(:libelle), LOWER(:mois)))
        """, Db.params("id", Db.uuid(), "placeId", placeId, "montant", montant, "libelle", libelle, "mois", moisSeul, "year", year));
  }

  /** Copie sur l'année les places de l'année précédente qui n'y existent pas encore ; renvoie leur nombre. */
  public int reconduirePlaces(int year) {
    return db.update("""
        INSERT INTO "MarketPlace" ("id", "numeroPlace", "type", "zone", "occupantId", "activite", "telephone", "dateAttribution", "tarif", "periode", "statut", "year", "createdAt", "updatedAt")
        SELECT gen_random_uuid()::text, p."numeroPlace", p."type", p."zone", p."occupantId", p."activite", p."telephone", p."dateAttribution", p."tarif", p."periode", p."statut", :year, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
        FROM "MarketPlace" p
        WHERE p."year" = :precedente AND NOT EXISTS (SELECT 1 FROM "MarketPlace" c WHERE c."numeroPlace" = p."numeroPlace" AND c."year" = :year)
        """, Db.params("year", year, "precedente", year - 1));
  }
}
