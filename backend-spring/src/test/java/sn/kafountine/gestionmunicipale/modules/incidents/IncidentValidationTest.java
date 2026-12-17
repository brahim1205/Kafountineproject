package sn.kafountine.gestionmunicipale.modules.incidents;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static sn.kafountine.gestionmunicipale.shared.web.ChaineMvc.uneErreur;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import sn.kafountine.gestionmunicipale.shared.web.ChaineMvc;

/** Bean Validation du corps de PATCH /api/v1/incidents/{id}. */
class IncidentValidationTest {
  private static final String ID = "0b6f8f0e-5d2a-4c3b-9a1e-2f4d6c8b0a12";
  private static final String STATUT_INVALIDE = "Option invalide : une valeur parmi \"nouveau\"|\"en_cours\"|\"traite\" attendue";
  private IncidentService service;
  private MockMvc mvc;

  @BeforeEach
  void preparer() {
    service = mock(IncidentService.class);
    mvc = ChaineMvc.pour(new IncidentController(service));
  }

  private ResultActions modifier(String json) throws Exception {
    return mvc.perform(patch("/api/v1/incidents/" + ID).contentType(MediaType.APPLICATION_JSON).content(json));
  }

  @Test
  void leStatutEstObligatoireEtFermé() throws Exception {
    modifier("{}").andExpect(uneErreur("statut", STATUT_INVALIDE));
    modifier("{\"statut\": \"supprime\"}").andExpect(uneErreur("statut", STATUT_INVALIDE));
    verifyNoInteractions(service);
  }

  @Test
  void uneNoteFaiteDEspacesVautPasDeNote() throws Exception {
    modifier("{\"statut\": \"traite\", \"note\": \"   \"}").andExpect(status().isOk());
    verify(service).mettreAJour(eq(ID), eq("traite"), isNull(), any());
  }
}
