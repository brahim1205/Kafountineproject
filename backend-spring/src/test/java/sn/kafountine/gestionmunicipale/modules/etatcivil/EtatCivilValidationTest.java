package sn.kafountine.gestionmunicipale.modules.etatcivil;

import static org.hamcrest.Matchers.contains;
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
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import sn.kafountine.gestionmunicipale.shared.web.ChaineMvc;
import sn.kafountine.gestionmunicipale.shared.audit.AuditTrail;

/** Bean Validation des corps de POST et PUT /api/v1/etat-civil. */
class EtatCivilValidationTest {
  private static final String ID = "0b6f8f0e-5d2a-4c3b-9a1e-2f4d6c8b0a12";
  private EtatCivilService service;
  private MockMvc mvc;

  @BeforeEach
  void preparer() {
    service = mock(EtatCivilService.class);
    mvc = ChaineMvc.pour(new EtatCivilController(service, mock(AuditTrail.class)));
  }

  private ResultActions creer(String json) throws Exception {
    return mvc.perform(post("/api/v1/etat-civil").contentType(MediaType.APPLICATION_JSON).content(json));
  }

  private static String demande(String champs) {
    return ("{\"contribuableId\": \"" + ID + "\", \"typeDocument\": \"Extrait de naissance\", \"exemplaires\": 2, \"montant\": 600%s}")
        .formatted(champs.isEmpty() ? "" : ", " + champs);
  }

  @Test
  void lesChampsObligatoiresSontSignalesDansLOrdre() throws Exception {
    creer("{}").andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.details[*].field").value(contains("contribuableId", "typeDocument", "exemplaires", "montant")));
    verifyNoInteractions(service);
  }

  @Test
  void lesValeursSontControlees() throws Exception {
    creer(demande("").replace(ID, "abc")).andExpect(uneErreur("contribuableId", "Identifiant invalide"));
    creer(demande("").replace("\"exemplaires\": 2", "\"exemplaires\": 0")).andExpect(uneErreur("exemplaires", "Nombre d’exemplaires invalide"));
    creer(demande("").replace("\"exemplaires\": 2", "\"exemplaires\": 1.5"))
        .andExpect(uneErreur("exemplaires", "Entrée invalide : entier attendu, nombre reçu"));
    creer(demande("\"modePaiement\": \"BITCOIN\"")).andExpect(uneErreur("modePaiement",
        "Option invalide : une valeur parmi \"ESPECE\"|\"VIREMENT\"|\"MOBILE_MONEY\"|\"CHEQUE\" attendue"));
    creer(demande("\"statut\": \"PERDUE\"")).andExpect(status().isBadRequest());
    verifyNoInteractions(service);
  }

  @Test
  void enModificationDesObservationsVidesSontTransmisesPourEtreEffacees() throws Exception {
    mvc.perform(put("/api/v1/etat-civil/" + ID).contentType(MediaType.APPLICATION_JSON).content("{\"observations\": \"\"}"))
        .andExpect(status().isOk());
    org.mockito.ArgumentCaptor<EtatCivilService.Input> entree = org.mockito.ArgumentCaptor.forClass(EtatCivilService.Input.class);
    verify(service).update(any(), eq(ID), entree.capture());
    org.junit.jupiter.api.Assertions.assertTrue(entree.getValue().observationsProvided());
    org.junit.jupiter.api.Assertions.assertNull(entree.getValue().typeDocument());
  }
}
