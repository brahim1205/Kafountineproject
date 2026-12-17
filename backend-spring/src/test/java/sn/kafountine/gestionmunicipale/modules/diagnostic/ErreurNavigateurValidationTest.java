package sn.kafountine.gestionmunicipale.modules.diagnostic;

import static org.mockito.Mockito.mock;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static sn.kafountine.gestionmunicipale.shared.web.ChaineMvc.uneErreur;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import sn.kafountine.gestionmunicipale.shared.web.ChaineMvc;
import sn.kafountine.gestionmunicipale.shared.errors.JournalIncidents;

/** Bean Validation du corps de POST /api/v1/client-errors. */
class ErreurNavigateurValidationTest {
  private MockMvc mvc;

  @BeforeEach
  void preparer() {
    mvc = ChaineMvc.pour(new ClientErrorController(mock(JournalIncidents.class)));
  }

  private ResultActions signaler(String json) throws Exception {
    return mvc.perform(post("/api/v1/client-errors").contentType(MediaType.APPLICATION_JSON).content(json));
  }

  @Test
  void uneErreurValideEstAcceptee() throws Exception {
    signaler("{\"message\": \"TypeError: x\", \"page\": \"/marche\"}").andExpect(status().isOk());
  }

  @Test
  void leMessageEstObligatoireEtLaPileLimitee() throws Exception {
    signaler("{\"message\": \"  \"}").andExpect(uneErreur("message", "Message invalide"));
    signaler("{\"message\": \"x\", \"stack\": \"" + "a".repeat(8001) + "\"}")
        .andExpect(uneErreur("stack", "Trop grand : chaîne de caractères doit avoir <=8000 caractères"));
  }
}
