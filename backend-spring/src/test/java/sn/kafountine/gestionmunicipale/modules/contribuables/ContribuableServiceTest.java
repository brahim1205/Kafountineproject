package sn.kafountine.gestionmunicipale.modules.contribuables;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import sn.kafountine.gestionmunicipale.shared.audit.AuditTrail;
import sn.kafountine.gestionmunicipale.shared.errors.AppException;

/** Fiche d'un contribuable : unicité, champs obligatoires et date de naissance, sans base de données. */
class ContribuableServiceTest {
  private ContribuableRepository fiches;
  private ContribuableService service;

  @BeforeEach
  void preparer() {
    fiches = mock(ContribuableRepository.class);
    service = new ContribuableService(fiches, mock(AuditTrail.class));
    when(fiches.parId("c1")).thenReturn(fiche("c1", "77 123 45 67"));
  }

  private static Contribuable fiche(String id, String telephone) {
    return new Contribuable(id, null, "Diatta", "Awa", Instant.EPOCH, "Kafountine", "Escale", telephone, null, null, "PARTICULIER", null, 0, true,
        Instant.EPOCH, Instant.EPOCH);
  }

  private static ContribuableInput saisie(String nin, String telephone, String dateNaiss) {
    return new ContribuableInput(nin, "Diatta", "Awa", dateNaiss, "Kafountine", "Escale", telephone, null, null, null, null, null, null);
  }

  private void refuse(int statut, org.junit.jupiter.api.function.Executable action) {
    assertEquals(statut, assertThrows(AppException.class, action).status());
    verify(fiches, never()).inserer(anyMap(), any());
    verify(fiches, never()).modifier(anyString(), anyMap(), any());
  }

  @Test
  void unNinDejaPrisEstRefuse() {
    when(fiches.parNin("1765198500123")).thenReturn(fiche("c2", "780000000"));
    refuse(409, () -> service.create(saisie("1765198500123", "771112233", "1990-01-01")));
  }

  @Test
  void unTelephoneDejaPrisEstRefuse() {
    when(fiches.parTelephone("771234567")).thenReturn(fiche("c1", "77 123 45 67"));
    refuse(409, () -> service.create(saisie(null, "771234567", "1990-01-01")));
  }

  @Test
  void uneNaissanceFutureEstRefusee() {
    refuse(400, () -> service.create(saisie(null, "771112233", "2999-01-01")));
    refuse(400, () -> service.update("c1", saisie(null, null, "2999-01-01")));
  }

  @Test
  void reecrireSonPropreNumeroEstPermis() {
    when(fiches.parTelephone(anyString())).thenReturn(fiche("c1", "77 123 45 67"));
    service.update("c1", saisie(null, "+221771234567", null));
    verify(fiches).modifier(eq("c1"), anyMap(), any());
  }

  @Test
  void prendreLeNumeroDUnAutreEstRefuse() {
    when(fiches.parTelephone("780000000")).thenReturn(fiche("c2", "780000000"));
    refuse(409, () -> service.update("c1", saisie(null, "780000000", null)));
  }

  // Un champ obligatoire vidé est refusé avant le service : voir ContribuablesValidationTest.

  @Test
  void uneModificationPartielleNeToucheQueLeChampEnvoye() {
    service.update("c1", new ContribuableInput(null, null, null, null, null, "Quartier Nord", null, null, null, null, null, null, null));
    verify(fiches).modifier(eq("c1"), eq(java.util.Map.of("adresse", "Quartier Nord")), any());
  }

  @Test
  void unDoublonRefuseParLaBaseDonneLeMeme409() {
    // Deux agents enregistrent le même numéro au même instant : le contrôle passe pour les deux, l'index tranche.
    org.mockito.Mockito.doThrow(new org.springframework.dao.DuplicateKeyException("violates unique constraint \"Contribuable_telephone_cle_key\""))
        .when(fiches).inserer(anyMap(), any());
    AppException refus = assertThrows(AppException.class, () -> service.create(saisie(null, "771234567", "1990-01-01")));
    assertEquals(409, refus.status());
    assertEquals(ContribuableService.TELEPHONE_PRIS, refus.getMessage());
  }

  @Test
  void unDoublonSurUneAutreContrainteNEstPasMasque() {
    org.springframework.dao.DuplicateKeyException inconnu = new org.springframework.dao.DuplicateKeyException("violates unique constraint \"autre\"");
    org.mockito.Mockito.doThrow(inconnu).when(fiches).modifier(anyString(), anyMap(), any());
    assertSame(inconnu, assertThrows(org.springframework.dao.DuplicateKeyException.class,
        () -> service.update("c1", new ContribuableInput(null, null, null, null, null, "Quartier Nord", null, null, null, null, null, null, null))));
  }
}
