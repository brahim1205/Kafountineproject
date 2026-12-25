package sn.kafountine.gestionmunicipale.shared.errors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;

/** Une erreur du client reçoit son code et son message, sans être comptée comme incident. */
class ErrorHandlingTest {
  private final JournalIncidents incidents = mock(JournalIncidents.class);
  private final ErrorHandling handling = new ErrorHandling(incidents);
  private final MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/transactions");

  private static void attendu(int statut, String message, ResponseEntity<Map<String, Object>> reponse) {
    assertEquals(statut, reponse.getStatusCode().value());
    assertEquals(message, reponse.getBody().get("message"));
    assertEquals(false, reponse.getBody().get("success"));
  }

  @Test
  void codesDesErreursDuClient() {
    attendu(404, "Route non trouvée", handling.notFound(request));
    attendu(405, "Méthode non autorisée", handling.methode(request));
    attendu(413, "Fichier trop volumineux.", handling.tropVolumineux(request));
    attendu(415, "Type de contenu non pris en charge.", handling.typeDeContenu(request));
    attendu(400, "Requête invalide.", handling.requeteInvalide(request));
    verifyNoInteractions(incidents);
  }

  @Test
  void uneErreurMetierGardeSonCodeEtSonMessage() {
    attendu(409, "Cette caisse est déjà clôturée.", handling.app(AppException.conflict("Cette caisse est déjà clôturée."), request));
  }

  @Test
  void unClientPartiNEstPasUnIncident() {
    handling.clientParti();
    verifyNoInteractions(incidents);
  }
}
