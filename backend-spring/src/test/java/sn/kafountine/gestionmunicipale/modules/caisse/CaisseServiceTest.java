package sn.kafountine.gestionmunicipale.modules.caisse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import sn.kafountine.gestionmunicipale.shared.audit.Actor;
import sn.kafountine.gestionmunicipale.shared.audit.AuditTrail;
import sn.kafountine.gestionmunicipale.shared.errors.AppException;

/** Règles de la caisse (clôture, validation, réouverture), testées sans base grâce au repository simulé. */
class CaisseServiceTest {
  private static final Actor AGENT = new Actor("agent-1", "AGENT", "127.0.0.1");
  private static final Actor REGISSEUR = new Actor("regisseur-1", "REGISSEUR", "127.0.0.1");
  private static final LocalDate AUJOURDHUI = LocalDate.now(ZoneOffset.UTC);

  private CaisseRepository caisses;
  private CaisseService service;

  @BeforeEach
  void preparer() {
    caisses = mock(CaisseRepository.class);
    service = new CaisseService(caisses, mock(AuditTrail.class));
    when(caisses.nomAgent(anyString())).thenReturn(Optional.of("Awa Diatta"));
    // Par défaut, aucune caisse n'est clôturée (Mockito renverrait une Map vide, lue comme une clôture).
    when(caisses.cloture(anyString(), any())).thenReturn(null);
    // Journée de l'agent : un ticket de 1 500 et un acte d'état civil de 500.
    when(caisses.encaissements(eq("agent-1"), any(), eq(false))).thenReturn(List.of(
        ligne("Tickets", 1500), ligne("État civil", 500)));
    when(caisses.encaissements(eq("agent-1"), any(), eq(true))).thenReturn(List.of(ligne("Tickets", 1500)));
  }

  private static Map<String, Object> ligne(String source, double montant) {
    return Map.of("source", source, "numero", "N-1", "libelle", "Place", "montant", montant, "mode", "ESPECE", "d", Instant.now());
  }

  private static Map<String, Object> cloture(String agentId, String statut) {
    return Map.of("id", "c1", "jour", AUJOURDHUI.toString(), "agentId", agentId, "statut", statut, "montantAttendu", 2000.0, "montantCompte", 2000.0);
  }

  @Test
  void lAttenduEstRecalculeParLeServeur() {
    service.cloturer(AGENT, AUJOURDHUI, null, 2000, null);
    ArgumentCaptor<CaisseRepository.NouvelleCloture> nouvelle = ArgumentCaptor.forClass(CaisseRepository.NouvelleCloture.class);
    verify(caisses).inserer(nouvelle.capture());
    assertEquals(2000.0, nouvelle.getValue().attendu());
    assertEquals(0.0, nouvelle.getValue().ecart());
  }

  @Test
  void unEcartSansExplicationEstRefuse() {
    assertEquals(400, assertThrows(AppException.class, () -> service.cloturer(AGENT, AUJOURDHUI, null, 1800, " ")).status());
    verify(caisses, never()).inserer(any());
  }

  @Test
  void unEcartExpliqueEstEnregistre() {
    service.cloturer(AGENT, AUJOURDHUI, null, 1800, "Billet abîmé");
    ArgumentCaptor<CaisseRepository.NouvelleCloture> nouvelle = ArgumentCaptor.forClass(CaisseRepository.NouvelleCloture.class);
    verify(caisses).inserer(nouvelle.capture());
    assertEquals(-200.0, nouvelle.getValue().ecart());
    assertEquals("Billet abîmé", nouvelle.getValue().observations());
  }

  @Test
  void onNeClotureJamaisALAvance() {
    assertEquals(400, assertThrows(AppException.class, () -> service.cloturer(AGENT, AUJOURDHUI.plusDays(1), null, 0, null)).status());
  }

  @Test
  void uneCaisseNeSeClotureQuUneFois() {
    when(caisses.cloture("agent-1", AUJOURDHUI)).thenReturn(cloture("agent-1", "CLOTUREE"));
    assertEquals(409, assertThrows(AppException.class, () -> service.cloturer(AGENT, AUJOURDHUI, null, 2000, null)).status());
  }

  @Test
  void unAgentNeClotureQueSaPropreCaisse() {
    assertEquals(403, assertThrows(AppException.class, () -> service.cloturer(AGENT, AUJOURDHUI, "agent-2", 0, null)).status());
  }

  @Test
  void leRegisseurNeCloturePasUneCaisseAvecDeLEtatCivil() {
    assertEquals(403, assertThrows(AppException.class, () -> service.cloturer(REGISSEUR, AUJOURDHUI, "agent-1", 2000, null)).status());
    verify(caisses, never()).inserer(any());
  }

  @Test
  void personneNeValideSaPropreCaisse() {
    when(caisses.verrouiller("c1")).thenReturn(Optional.of(cloture("regisseur-1", "CLOTUREE")));
    assertEquals(403, assertThrows(AppException.class, () -> service.valider(REGISSEUR, "c1")).status());
    verify(caisses, never()).valider(anyString(), anyString());
  }

  @Test
  void personneNeRouvreSaPropreCaisse() {
    when(caisses.verrouiller("c1")).thenReturn(Optional.of(cloture("regisseur-1", "CLOTUREE")));
    assertEquals(403, assertThrows(AppException.class, () -> service.rouvrir(REGISSEUR, "c1", "Erreur de saisie")).status());
    verify(caisses, never()).supprimer(anyString());
  }

  @Test
  void uneClotureValideeNeSeRouvrePlus() {
    when(caisses.verrouiller("c1")).thenReturn(Optional.of(cloture("agent-1", "VALIDEE")));
    assertEquals(409, assertThrows(AppException.class, () -> service.rouvrir(REGISSEUR, "c1", "Erreur de saisie")).status());
  }

  @Test
  void onNEnregistrePasSurUneCaisseCloturee() {
    when(caisses.estCloturee(eq("agent-1"), any())).thenReturn(true);
    assertEquals(409, assertThrows(AppException.class, () -> service.assertOuverte("agent-1", Instant.now())).status());
  }

  @Test
  void leJournalRepartitParModeEtParSource() {
    CaisseVues.Journal journal = service.journal(AGENT, AUJOURDHUI, null);
    assertEquals(2000.0, journal.total());
    assertEquals(2, journal.nombre());
    assertEquals(Map.of("ESPECE", 2000.0), journal.parMode());
    assertEquals(1500.0, journal.parSource().get("Tickets"));
    verify(caisses).encaissements(eq("agent-1"), any(), anyBoolean());
  }
}
