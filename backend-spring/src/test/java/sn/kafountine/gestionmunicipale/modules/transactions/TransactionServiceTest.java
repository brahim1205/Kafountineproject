package sn.kafountine.gestionmunicipale.modules.transactions;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.time.Year;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import sn.kafountine.gestionmunicipale.modules.caisse.CaisseOuverte;
import sn.kafountine.gestionmunicipale.shared.audit.Actor;
import sn.kafountine.gestionmunicipale.shared.audit.AuditTrail;
import sn.kafountine.gestionmunicipale.shared.domain.ContribuableLookup;
import sn.kafountine.gestionmunicipale.shared.errors.AppException;
import sn.kafountine.gestionmunicipale.shared.numbering.NumeroSequence;

/** Règles de montant des tickets, testées sans base de données grâce au repository simulé. */
class TransactionServiceTest {
  private static final Actor REGISSEUR = new Actor("u-regisseur", "REGISSEUR", "127.0.0.1");
  private static final Actor AGENT = new Actor("u-agent", "AGENT", "127.0.0.1");
  private static final Actor SUPER_ADMIN = new Actor("u-super", "SUPER_ADMIN", "127.0.0.1");

  private TransactionRepository tickets;
  private TaxCatalog catalog;
  private ContribuableLookup contribuables;
  private TransactionService service;

  @BeforeEach
  void preparer() {
    tickets = mock(TransactionRepository.class);
    contribuables = mock(ContribuableLookup.class);
    catalog = mock(TaxCatalog.class);
    service = new TransactionService(tickets, catalog, mock(CategoryLabels.class), mock(NumeroSequence.class), mock(AuditTrail.class),
        mock(CaisseOuverte.class), contribuables);
    when(contribuables.findById("c1")).thenReturn(new ContribuableLookup.Resume("c1", "Diatta", "Awa", null, "771234567", "Escale"));
    when(catalog.listServices("marche")).thenReturn(List.of(new TaxCatalog.Service("place", "Place", 100, "unité", null)));
    when(tickets.resume("t1")).thenReturn(Optional.of(new TransactionRepository.Resume("TK-1", 1500, "Place")));
    when(tickets.origine("t1")).thenReturn(Optional.of(new TransactionRepository.Origine(Year.now().getValue(), "u-agent", Instant.now())));
    when(tickets.tarification("t1")).thenReturn(Optional.of(new TransactionRepository.Tarification("marche", "Place", 15, 1500)));
    when(tickets.statut("t1")).thenReturn("PAYE");
    when(tickets.modifier(anyString(), anyMap(), any())).thenReturn(1);
    when(tickets.ligne(anyString())).thenAnswer(appel -> new Ticket(appel.getArgument(0), "TK-1", "c1", "u-agent", "marche", "Place", 15, 100, 1500,
        "ESPECE", "PAYE", Instant.now(), Year.now().getValue(), Instant.now(), Instant.now()));
  }

  private static TransactionService.UpdateInput montant(double montant) {
    return new TransactionService.UpdateInput(null, null, null, null, montant, null, null);
  }

  @Test
  void leRegisseurNePeutPasBaisserLeMontantDuRecu() {
    AppException refus = assertThrows(AppException.class, () -> service.update(REGISSEUR, "t1", montant(100)));
    assertEquals(403, refus.status());
    verify(tickets, never()).modifier(anyString(), anyMap(), any());
  }

  @Test
  void leRegisseurPeutRenvoyerLeMontantInchange() {
    service.update(REGISSEUR, "t1", new TransactionService.UpdateInput(null, null, null, null, 1500.0, "MOBILE_MONEY", null));
    ArgumentCaptor<Map<String, Object>> colonnes = colonnes();
    verify(tickets).modifier(eq("t1"), colonnes.capture(), any());
    assertEquals(Map.of("modePaiement", "MOBILE_MONEY"), colonnes.getValue());
  }

  @Test
  void changerLaQuantiteRecalculeAuTarifOfficiel() {
    service.update(REGISSEUR, "t1", new TransactionService.UpdateInput(null, null, null, 20, 1.0, null, null));
    ArgumentCaptor<Map<String, Object>> colonnes = colonnes();
    verify(tickets).modifier(eq("t1"), colonnes.capture(), any());
    assertEquals(2000.0, colonnes.getValue().get("montant"));
  }

  @Test
  void leSuperAdministrateurCorrigeLeMontantLibrement() {
    service.update(SUPER_ADMIN, "t1", montant(1800));
    ArgumentCaptor<Map<String, Object>> colonnes = colonnes();
    verify(tickets).modifier(eq("t1"), colonnes.capture(), any());
    assertEquals(1800.0, colonnes.getValue().get("montant"));
  }

  @Test
  void leStatutNeSeModifiePasParUneModification() {
    AppException refus = assertThrows(AppException.class,
        () -> service.update(REGISSEUR, "t1", new TransactionService.UpdateInput(null, null, null, null, null, null, "ANNULE")));
    assertEquals(400, refus.status());
  }

  @Test
  void uneRecetteDejaAnnuleeNeSAnnulePasDeuxFois() {
    when(tickets.annuler("t1")).thenReturn(0);
    assertEquals(409, assertThrows(AppException.class, () -> service.delete(REGISSEUR, "t1")).status());
  }

  @Test
  void unAgentNePeutPasEnregistrerUnServiceHorsTarif() {
    EnregistrementTicket.CreateInput hors = new EnregistrementTicket.CreateInput("c1", "u-agent", "marche", null, "Service inventé", 1, 5.0, null, null, null);
    assertEquals(400, assertThrows(AppException.class, () -> service.create(AGENT, hors)).status());
    verify(tickets, never()).inserer(any());
  }

  @Test
  void leMontantDuTicketEstCeluiDuTarifPasCeluiDuNavigateur() {
    EnregistrementTicket.CreateInput place = new EnregistrementTicket.CreateInput("c1", "u-agent", "marche", null, "Place", 3, 1.0, null, null, null);
    service.create(AGENT, place);
    ArgumentCaptor<TransactionRepository.Nouveau> nouveau = ArgumentCaptor.forClass(TransactionRepository.Nouveau.class);
    verify(tickets).inserer(nouveau.capture());
    assertEquals(300.0, nouveau.getValue().montant());
  }

  @SuppressWarnings("unchecked")
  private static ArgumentCaptor<Map<String, Object>> colonnes() {
    return ArgumentCaptor.forClass(Map.class);
  }

  private static EnregistrementTicket.CreateInput ticket(String contribuableId, String service) {
    return new EnregistrementTicket.CreateInput(contribuableId, "u-agent", "marche", null, service, 1, 100.0, null, null, null);
  }

  @Test
  void unContribuableInconnuEstRefuseEnClair() {
    AppException creation = assertThrows(AppException.class, () -> service.create(AGENT, ticket("inconnu", "Place")));
    assertEquals(404, creation.status());
    assertEquals("Contribuable introuvable.", creation.getMessage());
    assertEquals(404, assertThrows(AppException.class,
        () -> service.update(REGISSEUR, "t1", new TransactionService.UpdateInput("inconnu", null, null, null, null, null, null))).status());
    verify(tickets, never()).inserer(any());
    verify(tickets, never()).modifier(anyString(), anyMap(), any());
  }

  @Test
  void leQuaiNEnregistreQueSesDroitsAuGuichet() {
    Actor quai = new Actor("u-quai", "QUAI_PECHE", "127.0.0.1");
    assertEquals(403, assertThrows(AppException.class, () -> service.creerAuGuichet(quai, ticket("c1", "Place"))).status());
    verify(tickets, never()).inserer(any());
    // Un ticket émis par un autre module (taxe de passage) n'est pas limité.
    service.create(quai, ticket("c1", "Place"));
    service.creerAuGuichet(AGENT, ticket("c1", "Place"));
    verify(tickets, org.mockito.Mockito.times(2)).inserer(any());
  }
}
