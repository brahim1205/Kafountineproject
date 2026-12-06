package sn.kafountine.gestionmunicipale.modules.utilisateurs;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import sn.kafountine.gestionmunicipale.modules.auth.RevocationSessions;
import sn.kafountine.gestionmunicipale.shared.audit.Actor;
import sn.kafountine.gestionmunicipale.shared.audit.AuditTrail;
import sn.kafountine.gestionmunicipale.shared.domain.Compte;
import sn.kafountine.gestionmunicipale.shared.errors.AppException;

/** Droits sur les comptes et coupure des sessions quand un compte change de rôle ou de mot de passe. */
class UtilisateurServiceTest {
  private static final Actor SUPER_ADMIN = new Actor("sa-1", "SUPER_ADMIN", "127.0.0.1");
  private static final Actor ADMIN = new Actor("admin-1", "ADMIN", "127.0.0.1");
  private static final Actor REGISSEUR = new Actor("reg-1", "REGISSEUR", "127.0.0.1");

  private UtilisateurRepository comptes;
  private RevocationSessions sessions;
  private UtilisateurService service;

  @BeforeEach
  void preparer() {
    comptes = mock(UtilisateurRepository.class);
    sessions = mock(RevocationSessions.class);
    service = new UtilisateurService(comptes, mock(AuditTrail.class), sessions);
    when(comptes.parId("u1")).thenReturn(compte("AGENT"));
  }

  private static Compte compte(String role) {
    return new Compte("u1", "agent@kafountine.sn", "hash", "Diatta", "Awa", role, null, true, null, Instant.now(), Instant.now());
  }

  private static UtilisateurService.UserInput role(String role) {
    return new UtilisateurService.UserInput(null, null, null, role, null, false, null, null);
  }

  @Test
  void changerLeRoleCoupeLesSessionsOuvertes() {
    service.update(SUPER_ADMIN, "u1", role("QUAI_PECHE"));
    verify(sessions).revokeAll("u1");
  }

  @Test
  void changerLeNomNeCoupePasLesSessions() {
    service.update(SUPER_ADMIN, "u1", new UtilisateurService.UserInput(null, "Sagna", null, null, null, false, null, null));
    verify(sessions, never()).revokeAll(anyString());
  }

  @Test
  void desactiverUnCompteCoupeSesSessions() {
    service.update(SUPER_ADMIN, "u1", new UtilisateurService.UserInput(null, null, null, null, null, false, null, false));
    verify(sessions).revokeAll("u1");
  }

  @Test
  void seulUnSuperAdministrateurAttribueLeRoleSuperAdministrateur() {
    assertEquals(400, assertThrows(AppException.class, () -> service.update(ADMIN, "u1", role("SUPER_ADMIN"))).status());
    verify(comptes, never()).modifier(anyString(), any(), any());
  }

  @Test
  void leRegisseurNAttribueQueLesRolesDeTerrain() {
    assertEquals(400, assertThrows(AppException.class, () -> service.update(REGISSEUR, "u1", role("ADMIN"))).status());
    service.update(REGISSEUR, "u1", role("QUAI_PECHE"));
    verify(sessions).revokeAll("u1");
  }

  @Test
  void leRegisseurNeModifieQueLeRole() {
    UtilisateurService.UserInput email = new UtilisateurService.UserInput("autre@kafountine.sn", null, null, null, null, false, null, null);
    assertEquals(403, assertThrows(AppException.class, () -> service.update(REGISSEUR, "u1", email)).status());
  }

  @Test
  void leRegisseurNeGerePasLEncadrement() {
    when(comptes.parId("u2")).thenReturn(new Compte("u2", "admin@kafountine.sn", "hash", "Sané", "Moussa", "ADMIN", null, true, null, null, null));
    assertEquals(403, assertThrows(AppException.class, () -> service.update(REGISSEUR, "u2", role("AGENT"))).status());
  }

  @Test
  void personneNeSupprimeSonPropreCompte() {
    assertEquals(400, assertThrows(AppException.class, () -> service.delete(ADMIN, "admin-1")).status());
  }

  @Test
  void unCompteAyantDesTicketsEstDesactiveEtNonSupprime() {
    when(comptes.nombreDeTickets("u1")).thenReturn(3L);
    service.delete(SUPER_ADMIN, "u1");
    verify(comptes).desactiver("u1");
    verify(comptes, never()).supprimer(anyString());
    verify(sessions).revokeAll("u1");
  }
}
