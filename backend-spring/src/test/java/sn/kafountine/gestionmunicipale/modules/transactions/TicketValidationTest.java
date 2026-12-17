package sn.kafountine.gestionmunicipale.modules.transactions;

import static org.hamcrest.Matchers.contains;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static sn.kafountine.gestionmunicipale.shared.web.ChaineMvc.uneErreur;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import sn.kafountine.gestionmunicipale.shared.security.AuthUser;
import sn.kafountine.gestionmunicipale.shared.web.ChaineMvc;
import sn.kafountine.gestionmunicipale.shared.web.RequestContext;

/** Bean Validation des corps de POST et PUT /api/v1/transactions (ticket au guichet). */
class TicketValidationTest {
  private static final String ID = "0b6f8f0e-5d2a-4c3b-9a1e-2f4d6c8b0a12";
  private TransactionService service;
  private MockMvc mvc;

  @BeforeEach
  void preparer() {
    service = mock(TransactionService.class);
    mvc = ChaineMvc.pour(new TransactionsController(service));
  }

  /** L'agent connecté, comme le pose le contrôle d'accès. */
  private static RequestPostProcessor agent() {
    return (MockHttpServletRequest request) -> {
      request.setAttribute(RequestContext.USER, new AuthUser("agent-1", "session-1", "AGENT", "access"));
      return request;
    };
  }

  private ResultActions creer(String json) throws Exception {
    return mvc.perform(post("/api/v1/transactions").with(agent()).contentType(MediaType.APPLICATION_JSON).content(json));
  }

  @Test
  void lesChampsObligatoiresSontSignalesDansLOrdre() throws Exception {
    creer("{}").andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.details[*].field").value(contains("contribuableId", "type", "montant")))
        .andExpect(jsonPath("$.details[*].message").value(contains("ID contribuable invalide", "Type de transaction requis", "Le montant doit être positif")));
    verifyNoInteractions(service);
  }

  @Test
  void sansPrecisionUneUnitePayeeEnEspeces() throws Exception {
    creer("{\"contribuableId\": \"" + ID + "\", \"type\": \"Place de marché\", \"montant\": 1500, \"reference\": \"R-1\"}").andExpect(status().isCreated());
    ArgumentCaptor<EnregistrementTicket.CreateInput> entree = ArgumentCaptor.forClass(EnregistrementTicket.CreateInput.class);
    verify(service).creerAuGuichet(any(), entree.capture());
    assertEquals(1, entree.getValue().quantite());
    assertEquals("ESPECE", entree.getValue().modePaiement());
    assertEquals("PAYE", entree.getValue().statut());
  }

  @Test
  void quantiteStatutEtModeSontControles() throws Exception {
    String base = "{\"contribuableId\": \"" + ID + "\", \"type\": \"Place\", \"montant\": 1500, ";
    creer(base + "\"quantite\": 0}").andExpect(uneErreur("quantite", "Trop petit : nombre doit être >=1"));
    creer(base + "\"statut\": \"OFFERT\"}").andExpect(uneErreur("statut", "Option invalide : une valeur parmi \"PAYE\"|\"EN_ATTENTE\"|\"ANNULE\" attendue"));
    creer(base + "\"modePaiement\": \"TROC\"}").andExpect(status().isBadRequest());
    verifyNoInteractions(service);
  }

  @Test
  void laModificationAccepteUnChampSeul() throws Exception {
    mvc.perform(put("/api/v1/transactions/" + ID).contentType(MediaType.APPLICATION_JSON).content("{\"modePaiement\": \"CHEQUE\"}"))
        .andExpect(status().isOk());
    ArgumentCaptor<TransactionService.UpdateInput> entree = ArgumentCaptor.forClass(TransactionService.UpdateInput.class);
    verify(service).update(any(), eq(ID), entree.capture());
    assertEquals("CHEQUE", entree.getValue().modePaiement());
  }
}
