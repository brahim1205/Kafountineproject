package sn.kafountine.gestionmunicipale.modules.motos;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.Instant;
import org.junit.jupiter.api.Test;

class MotoDetteTest {
  private static final Instant ECHEANCE = Instant.parse("2026-03-10T23:59:59.999Z");

  @Test
  void aucuneDetteAvantEcheance() {
    assertEquals(0, MotoReglement.moisDus(ECHEANCE, false, Instant.parse("2026-03-10T12:00:00Z")));
  }

  @Test
  void unMoisDuJusteApresEcheance() {
    assertEquals(1, MotoReglement.moisDus(ECHEANCE, false, Instant.parse("2026-03-11T00:00:00Z")));
  }

  @Test
  void chaqueEcheanceDepasseeAjouteUnMois() {
    assertEquals(3, MotoReglement.moisDus(ECHEANCE, false, Instant.parse("2026-05-11T00:00:00Z")));
  }

  @Test
  void leDrapeauRetardCompteAuMoinsUnMois() {
    assertEquals(1, MotoReglement.moisDus(ECHEANCE, true, Instant.parse("2026-03-01T00:00:00Z")));
    assertEquals(1, MotoReglement.moisDus(null, true, Instant.parse("2026-03-01T00:00:00Z")));
  }

  @Test
  void sansEcheanceNiRetardRienNestDu() {
    assertEquals(0, MotoReglement.moisDus(null, false, Instant.parse("2026-03-01T00:00:00Z")));
  }

  @Test
  void leMontantDuCumuleTarifEtPenalite() {
    assertEquals(0, MotoReglement.montantDu(0));
    assertEquals(3 * (MotoReglement.TARIF_MENSUEL + MotoReglement.PENALITE_RETARD), MotoReglement.montantDu(3));
  }

  @Test
  void laLimiteSuivanteTombeLeDixDuMoisSuivant() {
    assertEquals(Instant.parse("2026-04-10T23:59:59.999Z"), MotoReglement.limiteApres(ECHEANCE));
    assertEquals(Instant.parse("2027-01-10T23:59:59.999Z"), MotoReglement.limiteApres(Instant.parse("2026-12-31T10:00:00Z")));
  }

  @Test
  void annulerUneCotisationRameneLEcheanceAuDixDuMoisPrecedent() {
    assertEquals(Instant.parse("2026-02-10T23:59:59.999Z"), MotoReglement.limiteAvant(ECHEANCE));
    assertEquals(ECHEANCE, MotoReglement.limiteAvant(MotoReglement.limiteApres(ECHEANCE)));
  }

  @Test
  void leMontantDUnPaiementSuitLeReglement() {
    assertEquals(MotoReglement.TARIF_MENSUEL, MotoReglement.montantPaiement(true, false));
    assertEquals(MotoReglement.TARIF_MENSUEL + MotoReglement.PENALITE_RETARD, MotoReglement.montantPaiement(true, true));
    assertEquals(MotoReglement.AMENDE_POLICE, MotoReglement.montantPaiement(false, true));
  }

  @Test
  void uneMotoEstEnRetardApresSonEcheanceOuSiElleEstMarquee() {
    Instant apres = Instant.parse("2026-03-11T00:00:00Z");
    assertEquals(false, MotoReglement.estEnRetard(false, ECHEANCE, Instant.parse("2026-03-10T12:00:00Z")));
    assertEquals(true, MotoReglement.estEnRetard(false, ECHEANCE, apres));
    assertEquals(true, MotoReglement.estEnRetard(true, null, apres));
  }

  @Test
  void leMoisCouvertPrecedeLaDateLimite() {
    assertEquals("février 2026", MotoReglement.moisCouvert(ECHEANCE));
  }
}
