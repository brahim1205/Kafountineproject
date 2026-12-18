package sn.kafountine.gestionmunicipale.modules.formations;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import sn.kafountine.gestionmunicipale.shared.web.ChaineMvc;

/** Bean Validation des corps de /api/v1/formations et /api/v1/jeunes. */
class FormationsValidationTest {
  private static final String ID = "0b6f8f0e-5d2a-4c3b-9a1e-2f4d6c8b0a12";
  private static final String FORMATION = "7c1d2e3f-4a5b-4c6d-8e9f-0a1b2c3d4e5f";
  private static final String FORMATION_VALIDE =
      "\"nom\": \"Couture\", \"domaine\": \"Artisanat\", \"duree\": \"3 mois\", \"responsable\": \"A. Diatta\", \"budget\": 100000";
  private FormationService service;
  private MockMvc mvc;

  @BeforeEach
  void preparer() {
    service = mock(FormationService.class);
    mvc = ChaineMvc.pour(new FormationsController(service));
  }

  private ResultActions envoyer(MockHttpServletRequestBuilder requete, String json) throws Exception {
    return mvc.perform(requete.contentType(MediaType.APPLICATION_JSON).content(json));
  }

  @Test
  void uneFormationExigeDesDatesLisibles() throws Exception {
    envoyer(post("/api/v1/formations"), "{" + FORMATION_VALIDE + ", \"dateFin\": \"2026-09-30\"}").andExpect(uneErreur("dateDebut", "Date invalide"));
    envoyer(post("/api/v1/formations"), "{" + FORMATION_VALIDE + ", \"dateDebut\": \"bientôt\", \"dateFin\": \"2026-09-30\"}")
        .andExpect(uneErreur("dateDebut", "Date invalide"));
    envoyer(put("/api/v1/formations/" + ID), "{\"dateFin\": \"31/02/abc\"}").andExpect(uneErreur("dateFin", "Date invalide"));
    envoyer(put("/api/v1/formations/" + ID), "{\"budget\": -5}").andExpect(uneErreur("budget", "Valeur positive ou nulle requise"));
    verifyNoInteractions(service);
  }

  @Test
  void uneFormationValideArriveRogneeAuService() throws Exception {
    envoyer(post("/api/v1/formations"), "{" + FORMATION_VALIDE.replace("Couture", " Couture ")
        + ", \"dateDebut\": \"2026-07-01\", \"dateFin\": \"2026-09-30\", \"statut\": \"PLANIFIEE\"}").andExpect(status().isCreated());
    ArgumentCaptor<FormationService.FormationInput> entree = ArgumentCaptor.forClass(FormationService.FormationInput.class);
    verify(service).createFormation(any(), entree.capture());
    assertEquals("Couture", entree.getValue().nom());
  }

  @Test
  void unJeuneExigeSaPieceSonTelephoneEtUnSexeConnu() throws Exception {
    String base = "\"nom\": \"Sané\", \"prenom\": \"Awa\", \"telephone\": \"771234567\", \"dateNaiss\": \"2004-03-12\"";
    envoyer(post("/api/v1/jeunes"), "{" + base + ", \"cni\": \"1234567890123\"}")
        .andExpect(uneErreur("sexe", "Option invalide : une valeur parmi \"M\"|\"F\"|\"AUTRE\" attendue"));
    envoyer(post("/api/v1/jeunes"), "{" + base + ", \"sexe\": \"F\"}").andExpect(uneErreur("cni", "CNI requis"));
    envoyer(post("/api/v1/jeunes"), "{" + base.replace("771234567", "12") + ", \"cni\": \"1234567890123\", \"sexe\": \"F\"}")
        .andExpect(uneErreur("telephone", "Numéro de téléphone invalide"));
    verifyNoInteractions(service);
  }

  @Test
  void lePointageExigeUnBooleen() throws Exception {
    String route = "/api/v1/jeunes/" + ID + "/formations/" + FORMATION + "/presences";
    envoyer(post(route), "{}").andExpect(uneErreur("present", "Entrée invalide : booléen attendu, indéfini reçu"));
    envoyer(post(route), "{\"present\": \"oui\"}").andExpect(uneErreur("present", "Entrée invalide : booléen attendu, chaîne de caractères reçu"));
    verifyNoInteractions(service);
    envoyer(post(route), "{\"present\": true}").andExpect(status().isOk());
    verify(service).pointer(any(), eq(ID), eq(FORMATION), eq(true));
  }
}
