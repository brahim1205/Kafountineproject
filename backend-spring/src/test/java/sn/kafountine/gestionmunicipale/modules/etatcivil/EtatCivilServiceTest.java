package sn.kafountine.gestionmunicipale.modules.etatcivil;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.time.Year;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import sn.kafountine.gestionmunicipale.modules.caisse.CaisseOuverte;
import sn.kafountine.gestionmunicipale.modules.transactions.TaxCatalog;
import sn.kafountine.gestionmunicipale.shared.audit.Actor;
import sn.kafountine.gestionmunicipale.shared.audit.AuditTrail;
import sn.kafountine.gestionmunicipale.shared.domain.ContribuableLookup;
import sn.kafountine.gestionmunicipale.shared.errors.AppException;
import sn.kafountine.gestionmunicipale.shared.numbering.NumeroSequence;

/** Règles d'argent de l'état civil : tarif officiel, caisse ouverte, acte délivré conservé. */
class EtatCivilServiceTest {
  private static final Actor AGENT = new Actor("agent-1", "ETAT_CIVIL", "127.0.0.1");
  private static final Actor SUPER_ADMIN = new Actor("sa-1", "SUPER_ADMIN", "127.0.0.1");
  private static final int ANNEE = Year.now().getValue();

  private EtatCivilRepository demandes;
  private CaisseOuverte caisse;
  private EtatCivilService service;

  @BeforeEach
  void preparer() {
    demandes = mock(EtatCivilRepository.class);
    caisse = mock(CaisseOuverte.class);
    ContribuableLookup contribuables = mock(ContribuableLookup.class);
    TaxCatalog catalog = mock(TaxCatalog.class);
    NumeroSequence numeros = mock(NumeroSequence.class);
    service = new EtatCivilService(demandes, contribuables, mock(AuditTrail.class), numeros, catalog, caisse);
    when(contribuables.findById("c1")).thenReturn(new ContribuableLookup.Resume("c1", "Diatta", "Awa", null, null, null));
    when(catalog.listServices("etat-civil")).thenReturn(List.of(new TaxCatalog.Service("extrait-naissance", "Extrait de naissance", 300, "acte", null)));
    when(numeros.next(any(), anyInt())).thenReturn("EC-1");
    when(demandes.inserer(anyString(), anyString(), anyString(), anyInt(), any())).thenAnswer(i -> enregistree((EtatCivilRepository.Demande) i.getArgument(4)));
    when(demandes.modifier(anyString(), any())).thenAnswer(i -> enregistree((EtatCivilRepository.Demande) i.getArgument(1)));
  }

  private static DemandeEtatCivil enregistree(EtatCivilRepository.Demande d) {
    return new DemandeEtatCivil("d1", "EC-1", d.contribuableId(), "agent-1", d.typeDocument(), d.exemplaires(), d.montant(), d.statut(),
        d.observations(), ANNEE, d.modePaiement(), d.encaisseLe(), d.encaissePar(), Instant.now(), Instant.now(), null, null, null);
  }

  private static DemandeEtatCivil existante(String statut) {
    return new DemandeEtatCivil("d1", "EC-1", "c1", "agent-1", "Extrait de naissance", 2, 600, statut, null, ANNEE, "ESPECE",
        "DELIVREE".equals(statut) ? Instant.now() : null, "DELIVREE".equals(statut) ? "agent-1" : null, Instant.now(), Instant.now(),
        new DemandeEtatCivil.Demandeur("Diatta", "Awa", null, null), "Sagna", "Fatou");
  }

  private static EtatCivilService.Input demande(Double montant, String statut) {
    return new EtatCivilService.Input("c1", "Extrait de naissance", 2, montant, statut, null, false, null);
  }

  private EtatCivilRepository.Demande inseree() {
    ArgumentCaptor<EtatCivilRepository.Demande> capture = ArgumentCaptor.forClass(EtatCivilRepository.Demande.class);
    verify(demandes).inserer(anyString(), anyString(), anyString(), anyInt(), capture.capture());
    return capture.getValue();
  }

  @Test
  void leMontantSuitLeTarifOfficielQuelQueSoitLeMontantEnvoye() {
    service.create(AGENT, demande(1.0, "DELIVREE"));
    assertEquals(600.0, inseree().montant());
  }

  @Test
  void seulLeSuperAdministrateurSaisitUnAutreMontant() {
    service.create(SUPER_ADMIN, demande(450.0, "DELIVREE"));
    assertEquals(450.0, inseree().montant());
  }

  @Test
  void unActeDelivreEstEnregistreDansLaCaisseDeLAgent() {
    service.create(AGENT, demande(null, "DELIVREE"));
    verify(caisse).assertOuverte(eq("agent-1"), any());
    assertEquals("agent-1", inseree().encaissePar());
  }

  @Test
  void uneDemandeEnAttenteNeTouchePasLaCaisse() {
    service.create(AGENT, demande(null, "EN_ATTENTE"));
    verify(caisse, never()).assertOuverte(anyString(), any());
    assertEquals(null, inseree().encaisseLe());
  }

  @Test
  void rienNEstEnregistreSurUneCaisseCloturee() {
    doThrow(AppException.conflict("La caisse est clôturée")).when(caisse).assertOuverte(eq("agent-1"), any());
    assertEquals(409, assertThrows(AppException.class, () -> service.create(AGENT, demande(null, "DELIVREE"))).status());
    verify(demandes, never()).inserer(anyString(), anyString(), anyString(), anyInt(), any());
  }

  @Test
  void unActeDelivreNeSeSupprimePas() {
    when(demandes.parId("d1")).thenReturn(existante("DELIVREE"));
    assertEquals(409, assertThrows(AppException.class, () -> service.delete(AGENT, "d1")).status());
    verify(demandes, never()).supprimer(anyString());
  }

  @Test
  void unAgentNeRejettePasUnActeDelivre() {
    when(demandes.parId("d1")).thenReturn(existante("DELIVREE"));
    EtatCivilService.Input rejet = new EtatCivilService.Input(null, null, null, null, "REJETEE", null, false, null);
    assertEquals(403, assertThrows(AppException.class, () -> service.update(AGENT, "d1", rejet)).status());
    verify(demandes, never()).modifier(anyString(), any());
  }

  @Test
  void enMiseAJourLeMontantEstRecalculeAuTarifOfficiel() {
    when(demandes.parId("d1")).thenReturn(existante("EN_ATTENTE"));
    service.update(AGENT, "d1", new EtatCivilService.Input(null, null, 3, 5.0, null, null, false, null));
    ArgumentCaptor<EtatCivilRepository.Demande> capture = ArgumentCaptor.forClass(EtatCivilRepository.Demande.class);
    verify(demandes).modifier(eq("d1"), capture.capture());
    assertEquals(900.0, capture.getValue().montant());
  }
}
