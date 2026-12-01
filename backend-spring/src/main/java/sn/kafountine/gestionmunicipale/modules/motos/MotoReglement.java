package sn.kafountine.gestionmunicipale.modules.motos;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** Règlement des motos-taxis : tarifs, échéances et calcul de la dette. Aucune dépendance : testable seul. */
public final class MotoReglement {
  public static final double DROIT_ADHESION = 5000;
  public static final double TARIF_MENSUEL = 2000;
  public static final double PENALITE_RETARD = 10000;
  public static final double AMENDE_POLICE = 25000;
  private static final DateTimeFormatter MONTH_FR = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.FRENCH);

  private MotoReglement() {}

  /** La cotisation d'un mois est due en fin de mois ; le retard commence après le 10 du mois suivant. */
  public static Instant limiteApres(Instant date) {
    LocalDate month = date.atZone(ZoneOffset.UTC).toLocalDate().withDayOfMonth(1).plusMonths(1);
    return month.withDayOfMonth(10).atTime(23, 59, 59, 999_000_000).toInstant(ZoneOffset.UTC);
  }

  /** Échéance qui précède : le 10 du mois d'avant, à la dernière milliseconde (annulation d'une cotisation). */
  public static Instant limiteAvant(Instant echeance) {
    LocalDate precedente = echeance.atZone(ZoneOffset.UTC).toLocalDate().withDayOfMonth(1).minusMonths(1);
    return precedente.withDayOfMonth(10).atTime(23, 59, 59, 999_000_000).toInstant(ZoneOffset.UTC);
  }

  public static String libelleMois(LocalDate date) {
    return MONTH_FR.format(date);
  }

  /** Le mois couvert par une échéance est celui qui précède sa date limite. */
  public static String moisCouvert(Instant limite) {
    return libelleMois(limite.atZone(ZoneOffset.UTC).toLocalDate().withDayOfMonth(1).minusMonths(1));
  }

  /** Une moto est en retard dès que son échéance est passée, ou qu'elle a été marquée en retard. */
  public static boolean estEnRetard(boolean marqueeEnRetard, Instant prochainPaiement, Instant now) {
    return marqueeEnRetard || (prochainPaiement != null && prochainPaiement.isBefore(now));
  }

  /** Nombre de cotisations échues et non payées : au moins une dès que la moto est en retard. */
  public static int moisDus(Instant echeance, boolean enRetard, Instant now) {
    int mois = 0;
    if (echeance != null) {
      Instant limite = echeance;
      while (limite.isBefore(now) && mois < 120) {
        mois++;
        limite = limiteApres(limite);
      }
    }
    return Math.max(mois, enRetard ? 1 : 0);
  }

  public static double montantDu(int mois) {
    return mois * (TARIF_MENSUEL + PENALITE_RETARD);
  }

  /** Montant d'un paiement : l'amende de police, ou la cotisation majorée de la pénalité si la moto est en retard. */
  public static double montantPaiement(boolean cotisation, boolean enRetard) {
    return !cotisation ? AMENDE_POLICE : TARIF_MENSUEL + (enRetard ? PENALITE_RETARD : 0);
  }
}
