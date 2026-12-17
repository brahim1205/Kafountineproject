package sn.kafountine.gestionmunicipale.modules.quaipeche;

import static org.hamcrest.Matchers.contains;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import sn.kafountine.gestionmunicipale.shared.web.ChaineMvc;

/**
 * Bean Validation des fiches du quai de pêche : un même DTO pour créer et modifier, avec des groupes de validation
 * (champs obligatoires à la création, champs figés en modification).
 */
class QuaiPecheValidationTest {
  private static final String ID = "0b6f8f0e-5d2a-4c3b-9a1e-2f4d6c8b0a12";
  private QuaiPecheService service;
  private TaxePassageService taxes;
  private MockMvc mvc;

  @BeforeEach
  void preparer() {
    service = mock(QuaiPecheService.class);
    taxes = mock(TaxePassageService.class);
    mvc = ChaineMvc.pour(new QuaiPecheController(service, taxes));
  }

  private ResultActions creer(String collection, String json) throws Exception {
    return mvc.perform(post("/api/v1/quai-peche/" + collection).contentType(MediaType.APPLICATION_JSON).content(json));
  }

  private ResultActions modifier(String collection, String json) throws Exception {
    return mvc.perform(put("/api/v1/quai-peche/" + collection + "/" + ID).contentType(MediaType.APPLICATION_JSON).content(json));
  }

  @Test
  void aLaCreationLesChampsObligatoiresSontExiges() throws Exception {
    creer("pecheurs", "{}").andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.details[*].field").value(contains("nom", "prenom")))
        .andExpect(jsonPath("$.details[*].message").value(contains("Nom requis", "Prénom requis")));
    creer("commissions", "{\"pecheurId\": \"" + ID + "\", \"typePoisson\": \"Thiof\"}").andExpect(uneErreur("poids", "Valeur positive requise"));
    verifyNoInteractions(service);
  }

  @Test
  void enModificationUnChampAbsentGardeSaValeur() throws Exception {
    modifier("pecheurs", "{\"statut\": \"INACTIF\"}").andExpect(status().isOk());
    ArgumentCaptor<QuaiPecheEntrees.Pecheur> entree = ArgumentCaptor.forClass(QuaiPecheEntrees.Pecheur.class);
    verify(service).modifierPecheur(any(), eq(ID), entree.capture());
    assertEquals("INACTIF", entree.getValue().statut());
    assertNull(entree.getValue().nom());
  }

  @Test
  void enModificationUnChampObligatoireNeSeVidePas() throws Exception {
    modifier("pecheurs", "{\"nom\": \"  \"}").andExpect(uneErreur("nom", "Nom requis"));
    modifier("camions", "{\"marque\": \"\"}").andExpect(uneErreur("marque", "Marque requise"));
    verifyNoInteractions(service);
  }

  @Test
  void lePecheurEtLeCamionSontFigesApresLaCreation() throws Exception {
    modifier("commissions", "{\"pecheurId\": \"" + ID + "\"}").andExpect(uneErreur("pecheurId", "Ce champ ne se modifie pas"));
    modifier("expeditions", "{\"camionId\": \"" + ID + "\"}").andExpect(uneErreur("camionId", "Ce champ ne se modifie pas"));
    modifier("expeditions", "{\"year\": 2026}").andExpect(uneErreur("year", "Ce champ ne se modifie pas"));
    verifyNoInteractions(service);
  }

  @Test
  void unCamionQuiRepartVideAUnPoidsDeZero() throws Exception {
    creer("expeditions", "{\"camionId\": \"" + ID + "\", \"poids\": 0, \"destination\": \"Dakar\"}").andExpect(status().isCreated());
    creer("expeditions", "{\"camionId\": \"" + ID + "\", \"poids\": -1}").andExpect(uneErreur("poids", "Poids positif ou nul requis (0 : camion vide)"));
  }

  @Test
  void laTaxeDePassageExigeUnPayeur() throws Exception {
    String route = "/api/v1/quai-peche/expeditions/" + ID + "/paiement";
    mvc.perform(post(route).contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(uneErreur("contribuableId", "Choisissez le payeur (contribuable)."));
    verifyNoInteractions(taxes);
    mvc.perform(post(route).contentType(MediaType.APPLICATION_JSON).content("{\"contribuableId\": \"" + ID + "\"}")).andExpect(status().isCreated());
    verify(taxes).enregistrer(any(), eq(ID), eq(ID), eq("ESPECE"));
  }
}
