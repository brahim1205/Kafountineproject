package sn.kafountine.gestionmunicipale.modules.caisse;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static sn.kafountine.gestionmunicipale.shared.web.ChaineMvc.uneErreur;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import sn.kafountine.gestionmunicipale.shared.web.ChaineMvc;

/** Bean Validation des corps de clôture et de réouverture de caisse. */
class CaisseValidationTest {
  private static final String ID = "0b6f8f0e-5d2a-4c3b-9a1e-2f4d6c8b0a12";
  private CaisseService service;
  private MockMvc mvc;

  @BeforeEach
  void preparer() {
    service = mock(CaisseService.class);
    mvc = ChaineMvc.pour(new CaisseController(service));
  }

  private ResultActions cloturer(String json) throws Exception {
    return mvc.perform(post("/api/v1/caisse/clotures").contentType(MediaType.APPLICATION_JSON).content(json));
  }

  @Test
  void leMontantCompteEstObligatoireEtPositif() throws Exception {
    cloturer("{}").andExpect(uneErreur("montantCompte", "Le montant compté doit être positif"));
    cloturer("{\"montantCompte\": -5}").andExpect(uneErreur("montantCompte", "Le montant compté doit être positif"));
    cloturer("{\"montantCompte\": 1500, \"agentId\": \"pas-un-id\"}").andExpect(uneErreur("agentId", "Identifiant invalide"));
    verifyNoInteractions(service);
  }

  @Test
  void uneClotureValideArriveAuService() throws Exception {
    cloturer("{\"montantCompte\": 1400, \"observations\": \" Il manque 100 FCFA \"}").andExpect(status().isCreated());
    verify(service).cloturer(any(), isNull(), isNull(), eq(1400.0), eq("Il manque 100 FCFA"));
  }

  @Test
  void laReouvertureExigeUnMotif() throws Exception {
    String route = "/api/v1/caisse/clotures/" + ID + "/rouvrir";
    mvc.perform(post(route).contentType(MediaType.APPLICATION_JSON).content("{\"motif\": \" ok \"}")).andExpect(uneErreur("motif", "Motif requis"));
    mvc.perform(post(route).contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(uneErreur("motif", "Motif requis"));
    verifyNoInteractions(service);
    mvc.perform(post(route).contentType(MediaType.APPLICATION_JSON).content("{\"motif\": \"recomptage\"}")).andExpect(status().isOk());
    verify(service).rouvrir(any(), eq(ID), eq("recomptage"));
  }
}
