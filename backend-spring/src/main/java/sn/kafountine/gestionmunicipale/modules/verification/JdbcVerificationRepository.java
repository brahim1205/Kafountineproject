package sn.kafountine.gestionmunicipale.modules.verification;

import java.util.Map;
import org.springframework.stereotype.Repository;
import sn.kafountine.gestionmunicipale.shared.persistence.Db;

/** Implémentation JDBC de {@link VerificationRepository}. */
@Repository
public class JdbcVerificationRepository implements VerificationRepository {
  private static final String RECUS = """
      SELECT * FROM (
        SELECT "numero" AS numero, 'Ticket' AS source, "service" AS objet, "montant", "createdAt" AS d,
               CASE WHEN "statut" = 'PAYE' THEN 'VALIDE' WHEN "statut" = 'ANNULE' THEN 'ANNULE' ELSE 'EN_ATTENTE' END AS etat
          FROM "Transaction"
        UNION ALL
        SELECT "numeroRecu", 'Motos', "type" || ' ' || COALESCE("mois", ''), "montant", COALESCE("datePaiement", "createdAt"),
               CASE WHEN "statut" = 'PAYE' THEN 'VALIDE' WHEN "statut" = 'ANNULE' THEN 'ANNULE' ELSE 'EN_ATTENTE' END
          FROM "MotoPayment" WHERE "numeroRecu" IS NOT NULL
        UNION ALL
        SELECT "numeroRecu", 'Marché', 'Loyer ' || COALESCE("periode", ''), "montant", COALESCE("datePaiement", "createdAt"),
               CASE WHEN "statut" = 'PAYE' THEN 'VALIDE' WHEN "statut" = 'ANNULE' THEN 'ANNULE' ELSE 'EN_ATTENTE' END
          FROM "MarketPayment" WHERE "numeroRecu" IS NOT NULL
        UNION ALL
        SELECT "numero", 'État civil', "typeDocument", "montant", COALESCE("encaisseLe", "createdAt"),
               CASE WHEN "statut" IN ('DELIVREE', 'VALIDE') THEN 'VALIDE' WHEN "statut" IN ('REJETEE', 'REJETE', 'ANNULEE') THEN 'ANNULE' ELSE 'EN_ATTENTE' END
          FROM "EtatCivilRequest"
        UNION ALL
        SELECT "numero", 'Urbanisme', "type", "montant", COALESCE("encaisseLe", "createdAt"),
               CASE WHEN "statut" = 'VALIDE' THEN 'VALIDE' WHEN "statut" IN ('REJETE', 'REJETEE', 'ANNULE') THEN 'ANNULE' ELSE 'EN_ATTENTE' END
          FROM "UrbanismeCase"
      ) r WHERE UPPER(r.numero) = UPPER(:numero) LIMIT 1
      """;

  private final Db db;

  public JdbcVerificationRepository(Db db) {
    this.db = db;
  }

  @Override
  public Recu recu(String numero) {
    Map<String, Object> r = db.one(RECUS, Db.params("numero", numero));
    return r == null ? null
        : new Recu(Db.str(r, "numero"), Db.str(r, "source"), Db.str(r, "objet"), Db.num(r, "montant"), Db.date(r, "d"), Db.str(r, "etat"));
  }
}
