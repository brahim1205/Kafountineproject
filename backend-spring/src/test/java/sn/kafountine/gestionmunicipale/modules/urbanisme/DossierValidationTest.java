package sn.kafountine.gestionmunicipale.modules.urbanisme;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static sn.kafountine.gestionmunicipale.shared.web.ChaineMvc.uneErreur;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import sn.kafountine.gestionmunicipale.shared.audit.AuditTrail;
import sn.kafountine.gestionmunicipale.shared.web.ChaineMvc;

/** Bean Validation des corps de POST et PUT /api/v1/urbanisme. */
class DossierValidationTest {
  private static final String ID = "0b6f8f0e-5d2a-4c3b-9a1e-2f4d6c8b0a12";
  private UrbanismeService service;
  private MockMvc mvc;

  @BeforeEach
  void preparer() {
    service = mock(UrbanismeService.class);
    when(service.create(any(), any())).thenReturn(mock(UrbanismeVues.Dossier.class));
    mvc = ChaineMvc.pour(new UrbanismeController(service, mock(AuditTrail.class)));
  }

  private ResultActions creer(String json) throws Exception {
    return mvc.perform(post("/api/v1/urbanisme").contentType(MediaType.APPLICATION_JSON).content(json));
  }

  private ResultActions modifier(String json) throws Exception {
    return mvc.perform(put("/api/v1/urbanisme/" + ID).contentType(MediaType.APPLICATION_JSON).content(json));
  }

  @Test
  void laCreationExigeLeDemandeurEtLeType() throws Exception {
    creer("{\"type\": \"PERMIS\"}").andExpect(uneErreur("contribuableId", "Identifiant invalide"));
    creer("{\"contribuableId\": \"" + ID + "\", \"type\": \" \"}").andExpect(uneErreur("type", "Type requis"));
    creer("{\"contribuableId\": \"" + ID + "\", \"type\": \"PERMIS\", \"surface\": -3}")
        .andExpect(uneErreur("surface", "Valeur positive ou nulle requise"));
    verifyNoInteractions(service);
  }

  @Test
  void leDemandeurNeChangePasEnModification() throws Exception {
    modifier("{\"contribuableId\": \"" + ID + "\"}").andExpect(uneErreur("", "Clé non reconnue : \"contribuableId\""));
    verifyNoInteractions(service);
  }

  @Test
  void uneDescriptionVideEstTransmisePourEtreEffacee() throws Exception {
    modifier("{\"description\": \"\"}").andExpect(status().isOk());
    ArgumentCaptor<UrbanismeService.Input> entree = ArgumentCaptor.forClass(UrbanismeService.Input.class);
    verify(service).update(any(), eq(ID), entree.capture());
    assertTrue(entree.getValue().descriptionProvided());
    assertFalse(entree.getValue().localisationProvided());
  }
}
