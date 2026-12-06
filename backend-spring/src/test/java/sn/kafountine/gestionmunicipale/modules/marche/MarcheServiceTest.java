package sn.kafountine.gestionmunicipale.modules.marche;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Year;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import sn.kafountine.gestionmunicipale.modules.caisse.CaisseOuverte;
import sn.kafountine.gestionmunicipale.shared.audit.Actor;
import sn.kafountine.gestionmunicipale.shared.audit.AuditTrail;
import sn.kafountine.gestionmunicipale.shared.domain.ContribuableLookup;
import sn.kafountine.gestionmunicipale.shared.errors.AppException;
import sn.kafountine.gestionmunicipale.shared.numbering.NumeroSequence;

/** Règles d'encaissement du marché, testées sans base grâce au repository simulé. */
class MarcheServiceTest {
  private static final Actor AGENT = new Actor("agent-1", "AGENT", "127.0.0.1");
  private static final Actor REGISSEUR = new Actor("regisseur-1", "REGISSEUR", "127.0.0.1");
  private static final int ANNEE = Year.now().getValue();

  private MarcheRepository marche;
  private MarcheService service;

  @BeforeEach
  void preparer() {
    marche = mock(MarcheRepository.class);
    service = new MarcheService(marche, mock(ContribuableLookup.class), mock(AuditTrail.class), mock(CaisseOuverte.class), mock(NumeroSequence.class),
        mock(LoyerService.class));
    when(marche.place("p1")).thenReturn(new PlaceMarche("p1", "A-12", "Étal", "Zone A", null, null, null, null, 5000, "mensuel", "OCCUPEE", ANNEE,
        PlaceMarche.Occupant.AUCUN));
    when(marche.paiementsDeLaPeriode(anyString(), anyString(), anyInt())).thenReturn(List.of());
    when(marche.insererPaiement(anyString(), anyString(), anyString(), anyString(), anyInt(), any())).thenAnswer(appel -> paiement("pay-1", "PAYE"));
  }

  private static PaiementMarche paiement(String id, String statut) {
    return new PaiementMarche(id, "p1", 5000, null, "Janvier " + ANNEE, statut, null, null, "ESPECE", null, ANNEE, null);
  }

  private static MarcheService.PaymentInput paiement(double montant) {
    return new MarcheService.PaymentInput("p1", montant, null, "Janvier " + ANNEE, null, null, ANNEE, null);
  }

  @Test
  void unAgentEncaisseLeTarifDeLaPlace() {
    assertEquals(5000.0, service.createPayment(AGENT, paiement(5000)).montant());
    verify(marche).verrouillerPlace("p1");
  }

  @Test
  void unAgentNePeutPasEncaisserUnAutreMontant() {
    assertEquals(400, assertThrows(AppException.class, () -> service.createPayment(AGENT, paiement(1000))).status());
    verify(marche, never()).insererPaiement(anyString(), anyString(), anyString(), anyString(), anyInt(), any());
  }

  @Test
  void unePeriodeDejaPayeeNeSePaiePasDeuxFois() {
    when(marche.paiementsDeLaPeriode("p1", "Janvier " + ANNEE, ANNEE)).thenReturn(List.of(new MarcheRepository.PaiementPeriode("ancien", "PAYE")));
    assertEquals(409, assertThrows(AppException.class, () -> service.createPayment(REGISSEUR, paiement(5000))).status());
  }

  @Test
  void unLoyerDuEstEncaissePasDuplique() {
    when(marche.paiementsDeLaPeriode("p1", "Janvier " + ANNEE, ANNEE)).thenReturn(List.of(new MarcheRepository.PaiementPeriode("du-1", "EN_ATTENTE")));
    when(marche.encaisserDu(eq("du-1"), any())).thenReturn(paiement("du-1", "PAYE"));
    service.createPayment(REGISSEUR, paiement(5000));
    verify(marche).encaisserDu(eq("du-1"), any());
    verify(marche, never()).insererPaiement(anyString(), anyString(), anyString(), anyString(), anyInt(), any());
  }

  @Test
  void unMontantNulOuNegatifEstRefuse() {
    assertEquals(400, assertThrows(AppException.class, () -> service.createPayment(REGISSEUR, paiement(0))).status());
  }

  @Test
  void unPaiementAnnuleNeSAnnulePasDeuxFois() {
    when(marche.verrouillerPaiement("pay-1")).thenReturn(paiement("pay-1", "ANNULE"));
    assertEquals(409, assertThrows(AppException.class, () -> service.cancelPayment(REGISSEUR, "pay-1", "Erreur")).status());
    verify(marche, never()).annulerPaiement(anyString());
  }

  @Test
  void unAgentNeBaissePasLeTarifDUnePlace() {
    MarcheService.PlaceInput moinsCher = new MarcheService.PlaceInput(null, null, null, null, null, false, null, false, 1000.0, null, null, null);
    assertEquals(403, assertThrows(AppException.class, () -> service.updatePlace(AGENT, "p1", moinsCher)).status());
    verify(marche, never()).modifierPlace(anyString(), any());
  }

  @Test
  void leStatutDUnePlaceEstNormalise() {
    assertEquals("LIBRE", MarcheService.normalizePlaceStatus("disponible"));
    assertEquals("OCCUPEE", MarcheService.normalizePlaceStatus(" occupee "));
    assertEquals("LIBRE", MarcheService.normalizePlaceStatus("inconnu"));
  }
}
