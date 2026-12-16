package sn.kafountine.gestionmunicipale.modules.formations;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import sn.kafountine.gestionmunicipale.shared.audit.Actor;
import sn.kafountine.gestionmunicipale.shared.audit.AuditTrail;
import sn.kafountine.gestionmunicipale.shared.errors.AppException;

class PeriodeFormationTest {
  private static final Actor AGENT = new Actor("a1", "AGENT", "127.0.0.1");
  private final FormationRepository formations = mock(FormationRepository.class);
  private final FormationService service = new FormationService(formations, mock(AuditTrail.class));

  private static FormationService.FormationInput periode(String debut, String fin) {
    return new FormationService.FormationInput("Couture", "Artisanat", "3 mois", "Awa", 0.0, debut, fin, null, 2026);
  }

  @Test
  void laFinNePrecedePasLeDebut() {
    assertEquals(400, assertThrows(AppException.class, () -> service.createFormation(AGENT, periode("2026-03-30", "2026-01-10"))).status());
    verify(formations, never()).insererFormation(anyString(), any());
  }

  @Test
  void uneFormationDUnJourEstPermise() {
    when(formations.insererFormation(anyString(), any())).thenThrow(new IllegalStateException("écriture atteinte"));
    assertThrows(IllegalStateException.class, () -> service.createFormation(AGENT, periode("2026-03-30", "2026-03-30")));
  }
}
