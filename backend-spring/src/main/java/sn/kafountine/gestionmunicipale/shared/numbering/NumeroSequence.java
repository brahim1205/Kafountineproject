package sn.kafountine.gestionmunicipale.shared.numbering;


/**
 * Numéros officiels consécutifs par série et par année (PrismaNumeroSequence côté Node), sur la même
 * table « NumeroCounter » : les deux backends peuvent numéroter en alternance sans doublon.
 */
public interface NumeroSequence {
  enum Series {
    TRANSACTION("transaction", "TX", 3, "Transaction", "numero"),
    ETAT_CIVIL("etatCivil", "EC", 5, "EtatCivilRequest", "numero"),
    URBANISME("urbanisme", "URB", 5, "UrbanismeCase", "numero"),
    COMMISSION("commission", "CF", 5, "FishCommission", "numero"),
    EXPEDITION("expedition", "EXP", 5, "ShippingExpedition", "numero"),
    RECU_MOTO("recuMoto", "MOTO", 5, "MotoPayment", "numeroRecu"),
    RECU_MARCHE("recuMarche", "MAR", 5, "MarketPayment", "numeroRecu");

    final String key;
    final String prefix;
    final int width;
    final String table;
    final String column;

    Series(String key, String prefix, int width, String table, String column) {
      this.key = key;
      this.prefix = prefix;
      this.width = width;
      this.table = table;
      this.column = column;
    }
  }

  /**
   * Numéro suivant. Rejoint la transaction de l'écriture : la ligne du compteur reste verrouillée jusqu'au
   * commit, et l'incrément est annulé si l'écriture échoue (pas de trou).
   */
  String next(Series series, int year);
}
