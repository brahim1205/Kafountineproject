package sn.kafountine.gestionmunicipale.modules.budget;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import sn.kafountine.gestionmunicipale.shared.audit.Actor;
import sn.kafountine.gestionmunicipale.shared.audit.AuditTrail;
import sn.kafountine.gestionmunicipale.shared.errors.AppException;

/** Demandes de dépense : seul le super administrateur décide, et une décision fige le montant. */
class BudgetServiceTest {
  private static final Actor ADMIN = new Actor("admin-1", "ADMIN", "127.0.0.1");
  private static final Actor SUPER_ADMIN = new Actor("sa-1", "SUPER_ADMIN", "127.0.0.1");

  private BudgetRepository budget;
  private BudgetService service;

  @BeforeEach
  void preparer() {
    budget = mock(BudgetRepository.class);
    service = new BudgetService(budget, mock(AuditTrail.class));
    when(budget.modifierDemande(anyString(), any())).thenAnswer(i -> {
      BudgetRepository.Demande d = i.getArgument(1);
      return new BudgetVues.Demande("b1", d.service(), d.description(), d.montant(), d.statut(), d.motif(), 2026, "admin-1", d.approvedById(), null, null);
    });
  }

  private static BudgetVues.Demande demande(String statut) {
    return new BudgetVues.Demande("b1", "Voirie", "Réparation", 50_000, statut, null, 2026, "admin-1", null, Instant.now(), Instant.now());
  }

  private static BudgetService.RequestInput statut(String statut, Double montant) {
    return new BudgetService.RequestInput(null, null, montant, statut, null, false, null);
  }

  @Test
  void unAdministrateurNApprouvePasUneDepense() {
    when(budget.demande("b1")).thenReturn(demande("EN_ATTENTE"));
    assertEquals(403, assertThrows(AppException.class, () -> service.updateRequest(ADMIN, "b1", statut("APPROUVE", null))).status());
    verify(budget, never()).modifierDemande(anyString(), any());
  }

  @Test
  void leSuperAdministrateurApprouveEtSigneLaDecision() {
    when(budget.demande("b1")).thenReturn(demande("EN_ATTENTE"));
    service.updateRequest(SUPER_ADMIN, "b1", statut("approuve", null));
    ArgumentCaptor<BudgetRepository.Demande> capture = ArgumentCaptor.forClass(BudgetRepository.Demande.class);
    verify(budget).modifierDemande(eq("b1"), capture.capture());
    assertEquals("APPROUVE", capture.getValue().statut());
    assertEquals("sa-1", capture.getValue().approvedById());
  }

  @Test
  void leMontantDUneDemandeDecideeNeChangePlus() {
    when(budget.demande("b1")).thenReturn(demande("APPROUVE"));
    assertEquals(400, assertThrows(AppException.class, () -> service.updateRequest(SUPER_ADMIN, "b1", statut(null, 80_000.0))).status());
  }

  @Test
  void uneDemandeSansMontantEstRefusee() {
    assertEquals(400, assertThrows(AppException.class,
        () -> service.createRequest(ADMIN, new BudgetService.RequestInput("Voirie", "Réparation", 0.0, null, null, false, null))).status());
    verify(budget, never()).insererDemande(anyString(), anyString(), anyString(), anyDouble(), anyInt(), anyString());
  }

  @Test
  void unMontantBudgetaireNegatifEstRefuse() {
    assertEquals(400, assertThrows(AppException.class,
        () -> service.createLine(ADMIN, new BudgetService.LineInput("F01", "Fournitures", null, false, -1.0, null, 2026))).status());
  }

  @Test
  void lesStatistiquesCalculentLeTauxDExecution() {
    when(budget.lignes(2026)).thenReturn(List.of(
        new BudgetVues.Ligne("l1", "F01", "Fournitures", null, 100_000, 25_000, 2026, null, null),
        new BudgetVues.Ligne("l2", "F02", "Carburant", null, 100_000, 75_000, 2026, null, null)));
    when(budget.demandes(2026)).thenReturn(List.of(demande("EN_ATTENTE"), demande("APPROUVE")));
    BudgetVues.Statistiques stats = service.stats(2026);
    assertEquals(200_000.0, stats.totalPrevu());
    assertEquals(100_000.0, stats.totalReste());
    assertEquals(50L, stats.tauxExecution());
  }
}
