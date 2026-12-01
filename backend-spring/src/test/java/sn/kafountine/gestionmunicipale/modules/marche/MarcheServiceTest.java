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
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import sn.kafountine.gestionmunicipale.modules.caisse.CaisseService;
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
    service = new MarcheService(marche, mock(ContribuableLookup.class), mock(AuditTrail.class), mock(CaisseService.class), mock(NumeroSequence.class),
        mock(LoyerService.class));
    Map<String, Object> place = new HashMap<>(Map.of("id", "p1", "numeroPlace", "A-12", "tarif", 5000.0, "year", ANNEE, "statut", "OCCUPEE"));
    when(marche.place("p1")).thenReturn(place);
    when(marche.paiementsDeLaPeriode(anyString(), anyString(), anyInt())).thenReturn(List.of());
    when(marche.insererPaiement(anyString(), anyString(), anyString(), anyString(), anyInt(), any())).thenAnswer(appel -> new HashMap<>(Map.of(
        "id", "pay-1", "placeId", "p1", "montant", 5000.0, "statut", "PAYE", "periode", "Janvier " + ANNEE)));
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
    when(marche.paiementsDeLaPeriode("p1", "Janvier " + ANNEE, ANNEE)).thenReturn(List.of(Map.of("id", "ancien", "statut", "PAYE")));
    assertEquals(409, assertThrows(AppException.class, () -> service.createPayment(REGISSEUR, paiement(5000))).status());
  }

  @Test
  void unLoyerDuEstEncaissePasDuplique() {
    when(marche.paiementsDeLaPeriode("p1", "Janvier " + ANNEE, ANNEE)).thenReturn(List.of(Map.of("id", "du-1", "statut", "EN_ATTENTE")));
    when(marche.encaisserDu(eq("du-1"), any())).thenReturn(new HashMap<>(Map.of("id", "du-1", "placeId", "p1", "montant", 5000.0, "statut", "PAYE")));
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
    when(marche.verrouillerPaiement("pay-1")).thenReturn(Map.of("id", "pay-1", "statut", "ANNULE"));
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
