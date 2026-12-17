package sn.kafountine.gestionmunicipale.modules.budget;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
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
import sn.kafountine.gestionmunicipale.shared.web.ChaineMvc;

/** Bean Validation des corps de /api/v1/budget (lignes et demandes). */
class BudgetValidationTest {
  private static final String ID = "0b6f8f0e-5d2a-4c3b-9a1e-2f4d6c8b0a12";
  private BudgetService service;
  private MockMvc mvc;

  @BeforeEach
  void preparer() {
    service = mock(BudgetService.class);
    mvc = ChaineMvc.pour(new BudgetController(service));
  }

  private ResultActions envoyer(org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder requete, String json) throws Exception {
    return mvc.perform(requete.contentType(MediaType.APPLICATION_JSON).content(json));
  }

  @Test
  void uneLigneExigeSonCodeSonLibelleEtUnPrevuPositif() throws Exception {
    envoyer(post("/api/v1/budget/lignes"), "{\"libelle\": \"Voirie\", \"prevu\": 10}").andExpect(uneErreur("code", "Code requis"));
    envoyer(post("/api/v1/budget/lignes"), "{\"code\": \"V1\", \"libelle\": \"Voirie\"}")
        .andExpect(uneErreur("prevu", "Valeur positive ou nulle requise"));
    envoyer(post("/api/v1/budget/lignes"), "{\"code\": \"V1\", \"libelle\": \"Voirie\", \"prevu\": 10, \"depense\": -1}")
        .andExpect(uneErreur("depense", "Valeur positive ou nulle requise"));
    envoyer(post("/api/v1/budget/lignes"), "{\"code\": \"" + "C".repeat(41) + "\", \"libelle\": \"Voirie\", \"prevu\": 10}")
        .andExpect(uneErreur("code", "Code requis (max 40)"));
    verifyNoInteractions(service);
  }

  @Test
  void uneLigneValideArriveRogneeAuService() throws Exception {
    envoyer(post("/api/v1/budget/lignes"), "{\"code\": \" V1 \", \"libelle\": \"Voirie\", \"prevu\": 10, \"year\": 2026}")
        .andExpect(status().isCreated());
    ArgumentCaptor<BudgetService.LineInput> entree = ArgumentCaptor.forClass(BudgetService.LineInput.class);
    verify(service).createLine(any(), entree.capture());
    assertEquals("V1", entree.getValue().code());
    assertEquals(2026, entree.getValue().year());
  }

  @Test
  void laDescriptionAbsenteEstGardeeEtLeNullLEfface() throws Exception {
    ArgumentCaptor<BudgetService.LineInput> entree = ArgumentCaptor.forClass(BudgetService.LineInput.class);
    envoyer(put("/api/v1/budget/lignes/" + ID), "{\"prevu\": 12}").andExpect(status().isOk());
    verify(service).updateLine(any(), eq(ID), entree.capture());
    assertFalse(entree.getValue().descriptionProvided());

    preparer();
    envoyer(put("/api/v1/budget/lignes/" + ID), "{\"description\": null}").andExpect(status().isOk());
    verify(service).updateLine(any(), eq(ID), entree.capture());
    assertTrue(entree.getValue().descriptionProvided());
    assertNull(entree.getValue().description());
  }

  @Test
  void uneDemandeExigeUnMontantStrictementPositif() throws Exception {
    envoyer(post("/api/v1/budget/demandes"), "{\"service\": \"Voirie\", \"description\": \"Sable\", \"montant\": 0}")
        .andExpect(uneErreur("montant", "Valeur positive requise"));
    envoyer(post("/api/v1/budget/demandes"), "{\"service\": \" \", \"description\": \"Sable\", \"montant\": 5}")
        .andExpect(uneErreur("service", "Service requis"));
    verifyNoInteractions(service);
  }

  @Test
  void laDecisionSurUneDemandeEstUneValeurConnue() throws Exception {
    envoyer(put("/api/v1/budget/demandes/" + ID), "{\"statut\": \"VALIDE\"}")
        .andExpect(uneErreur("statut", "Option invalide : une valeur parmi \"EN_ATTENTE\"|\"APPROUVE\"|\"REJETE\" attendue"));
    envoyer(put("/api/v1/budget/demandes/" + ID), "{\"year\": 2026}").andExpect(uneErreur("", "Clé non reconnue : \"year\""));
    verifyNoInteractions(service);
    envoyer(put("/api/v1/budget/demandes/" + ID), "{\"statut\": \"REJETE\", \"motif\": \" hors budget \"}").andExpect(status().isOk());
    ArgumentCaptor<BudgetService.RequestInput> entree = ArgumentCaptor.forClass(BudgetService.RequestInput.class);
    verify(service).updateRequest(any(), eq(ID), entree.capture());
    assertEquals("hors budget", entree.getValue().motif());
    assertTrue(entree.getValue().motifProvided());
  }
}
