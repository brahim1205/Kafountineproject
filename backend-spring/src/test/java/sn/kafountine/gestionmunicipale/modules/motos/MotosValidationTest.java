package sn.kafountine.gestionmunicipale.modules.motos;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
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

/** Bean Validation des corps de /api/v1/motos. */
class MotosValidationTest {
  private static final String ID = "0b6f8f0e-5d2a-4c3b-9a1e-2f4d6c8b0a12";
  private static final String PERSONNE = "7c1d2e3f-4a5b-4c6d-8e9f-0a1b2c3d4e5f";
  private MotoService service;
  private MotoPaiementService paiements;
  private MockMvc mvc;

  @BeforeEach
  void preparer() {
    service = mock(MotoService.class);
    paiements = mock(MotoPaiementService.class);
    mvc = ChaineMvc.pour(new MotosController(service, paiements));
  }

  private ResultActions envoyer(MockHttpServletRequestBuilder requete, String json) throws Exception {
    return mvc.perform(requete.contentType(MediaType.APPLICATION_JSON).content(json));
  }

  @Test
  void uneMotoCreeeExigeSaFicheEtSonProprietaire() throws Exception {
    String fiche = "\"matricule\": \"DK-1234-A\", \"marque\": \"Jakarta\", \"modele\": \"JK125\", \"annee\": 2021";
    envoyer(post("/api/v1/motos"), "{" + fiche + "}").andExpect(uneErreur("proprietaireId", "Identifiant invalide"));
    envoyer(post("/api/v1/motos"), "{" + fiche.replace("2021", "1850") + ", \"proprietaireId\": \"" + PERSONNE + "\"}")
        .andExpect(uneErreur("annee", "Trop petit : nombre doit être >=1900"));
    envoyer(post("/api/v1/motos"), "{" + fiche.replace("2021", "2021.5") + ", \"proprietaireId\": \"" + PERSONNE + "\"}")
        .andExpect(uneErreur("annee", "Entrée invalide : entier attendu, nombre reçu"));
    envoyer(post("/api/v1/motos"), "{" + fiche + ", \"proprietaireId\": \"" + PERSONNE + "\", \"prochainPaiement\": \"demain\"}")
        .andExpect(uneErreur("prochainPaiement", "Date invalide"));
    verifyNoInteractions(service);
  }

  @Test
  void uneMotoModifieeNExigeRienEtSignaleLesChampsEnvoyes() throws Exception {
    envoyer(put("/api/v1/motos/" + ID), "{\"couleur\": \" Rouge \"}").andExpect(status().isOk());
    ArgumentCaptor<MotoService.MotoInput> entree = ArgumentCaptor.forClass(MotoService.MotoInput.class);
    verify(service).update(any(), eq(ID), entree.capture());
    assertEquals("Rouge", entree.getValue().couleur());
    assertTrue(entree.getValue().couleurProvided());
  }

  @Test
  void unChangementExigeSonTypeSaPersonneEtSonMotif() throws Exception {
    String route = "/api/v1/motos/" + ID + "/changements";
    envoyer(post(route), "{\"type\": \"locataire\", \"personneId\": \"" + PERSONNE + "\", \"motif\": \"Vente\"}")
        .andExpect(uneErreur("type", "Option invalide : une valeur parmi \"proprietaire\"|\"conducteur\" attendue"));
    envoyer(post(route), "{\"type\": \"conducteur\", \"personneId\": \"" + PERSONNE + "\", \"motif\": \"ok\"}")
        .andExpect(uneErreur("motif", "Précisez le motif du changement"));
    verifyNoInteractions(service);
    envoyer(post(route), "{\"type\": \"conducteur\", \"personneId\": \"" + PERSONNE + "\", \"permis\": \" \", \"motif\": \"Départ\"}")
        .andExpect(status().isOk());
    verify(service).changement(any(), eq(ID), eq(false), eq(PERSONNE), isNull(), eq("Départ"));
  }

  @Test
  void unPaiementExigeSaMotoEtUnTypeConnu() throws Exception {
    envoyer(post("/api/v1/motos/paiements"), "{\"type\": \"COTISATION\"}").andExpect(uneErreur("motoId", "Identifiant invalide"));
    envoyer(post("/api/v1/motos/paiements"), "{\"motoId\": \"" + ID + "\", \"type\": \"VIGNETTE\"}")
        .andExpect(uneErreur("type", "Option invalide : une valeur parmi \"COTISATION\"|\"AMENDE_POLICE\" attendue"));
    envoyer(post("/api/v1/motos/paiements/" + ID + "/annuler"), "{}").andExpect(uneErreur("motif", "Motif requis"));
    verifyNoInteractions(paiements);
  }
}
