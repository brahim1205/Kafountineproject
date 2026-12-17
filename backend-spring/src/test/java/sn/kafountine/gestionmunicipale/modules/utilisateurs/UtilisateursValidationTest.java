package sn.kafountine.gestionmunicipale.modules.utilisateurs;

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

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import sn.kafountine.gestionmunicipale.shared.web.ChaineMvc;

/** Bean Validation des corps de POST et PUT /api/v1/users, par la vraie chaîne Spring MVC, le service étant simulé. */
class UtilisateursValidationTest {
  private static final String ID = "0b6f8f0e-5d2a-4c3b-9a1e-2f4d6c8b0a12";
  private static final String MOT_DE_PASSE = "MotDePasse-2026!";
  private UtilisateurService service;
  private MockMvc mvc;

  @BeforeEach
  void preparer() {
    service = mock(UtilisateurService.class);
    mvc = ChaineMvc.pour(new UtilisateursController(service));
  }

  private ResultActions creer(String json) throws Exception {
    return mvc.perform(post("/api/v1/users").contentType(MediaType.APPLICATION_JSON).content(json));
  }

  private ResultActions modifier(String json) throws Exception {
    return mvc.perform(put("/api/v1/users/" + ID).contentType(MediaType.APPLICATION_JSON).content(json));
  }

  private static String compte(String champs) {
    return ("{\"email\": \"awa.diatta@kafountine.sn\", \"nom\": \"Diatta\", \"prenom\": \"Awa\", \"role\": \"AGENT\", \"password\": \""
        + MOT_DE_PASSE + "\"%s}").formatted(champs.isEmpty() ? "" : ", " + champs);
  }

  private void refuse(ResultActions reponse, String champ, String message) throws Exception {
    reponse.andExpect(ChaineMvc.uneErreur(champ, message));
    verifyNoInteractions(service);
  }

  private UtilisateurService.UserInput creation() {
    ArgumentCaptor<UtilisateurService.UserInput> entree = ArgumentCaptor.forClass(UtilisateurService.UserInput.class);
    verify(service).create(any(), entree.capture());
    return entree.getValue();
  }

  private UtilisateurService.UserInput modification() {
    ArgumentCaptor<UtilisateurService.UserInput> entree = ArgumentCaptor.forClass(UtilisateurService.UserInput.class);
    verify(service).update(any(), eq(ID), entree.capture());
    return entree.getValue();
  }

  @Test
  void unCompteValideArriveNormaliseAuService() throws Exception {
    creer(compte("").replace("awa.diatta@kafountine.sn", "  Awa.Diatta@Kafountine.SN ")).andExpect(status().isCreated());
    UtilisateurService.UserInput entree = creation();
    assertEquals("awa.diatta@kafountine.sn", entree.email(), "email rogné et en minuscules");
    assertEquals("AGENT", entree.role());
    assertNull(entree.telephone());
    assertFalse(entree.telephoneProvided());
  }

  @Test
  void lesChampsObligatoiresSontExiges() throws Exception {
    refuse(creer(compte("").replace("\"Diatta\"", "\"  \"")), "nom", "Nom requis");
    refuse(creer(compte("").replace("\"email\": \"awa.diatta@kafountine.sn\", ", "")), "email", "Email invalide");
    refuse(creer(compte("").replace(", \"password\": \"" + MOT_DE_PASSE + "\"", "")), "password", "Mot de passe invalide");
  }

  @Test
  void unMotDePasseTropCourtEstRefuse() throws Exception {
    refuse(creer(compte("").replace(MOT_DE_PASSE, "court")), "password", "Mot de passe invalide");
    refuse(creer(compte("").replace(MOT_DE_PASSE, "x".repeat(129))), "password", "Mot de passe invalide (max 128)");
  }

  @Test
  void unRoleInconnuEstRefuse() throws Exception {
    refuse(creer(compte("").replace("\"AGENT\"", "\"MAIRE\"")), "role", "Option invalide : une valeur parmi \"ADMIN\"|\"SUPER_ADMIN\"|\"AGENT\"|"
        + "\"SERVICE_FINANCES\"|\"QUAI_PECHE\"|\"ETAT_CIVIL\"|\"REGISSEUR\" attendue");
  }

  @Test
  void leTelephoneEstFacultatifMaisControle() throws Exception {
    refuse(creer(compte("\"telephone\": \"inconnu\"")), "telephone", "Numéro de téléphone invalide");
    creer(compte("\"telephone\": \"77 123 45 67\"")).andExpect(status().isCreated());
    assertTrue(creation().telephoneProvided());
  }

  @Test
  void lesClesInconnuesEtLesMauvaisTypesSontRefuses() throws Exception {
    refuse(creer(compte("\"isActive\": true")), "", "Clé non reconnue : \"isActive\"");
    refuse(modifier("{\"isActive\": \"oui\"}"), "isActive", "Entrée invalide : booléen attendu, chaîne de caractères reçu");
  }

  @Test
  void leRegisseurPeutEnvoyerSeulementLeRole() throws Exception {
    modifier("{\"role\": \"QUAI_PECHE\"}").andExpect(status().isOk());
    UtilisateurService.UserInput entree = modification();
    assertEquals("QUAI_PECHE", entree.role());
    assertNull(entree.email());
    assertNull(entree.password());
    assertFalse(entree.telephoneProvided());
  }

  @Test
  void enModificationUnTelephoneVideEffaceLeNumero() throws Exception {
    modifier("{\"telephone\": \"\"}").andExpect(status().isOk());
    UtilisateurService.UserInput entree = modification();
    assertEquals("", entree.telephone());
    assertTrue(entree.telephoneProvided());
  }

  @Test
  void enModificationUnEmailVideOuUnMotDePasseCourtSontRefuses() throws Exception {
    refuse(modifier("{\"email\": \"\"}"), "email", "Email invalide");
    refuse(modifier("{\"password\": \"court\"}"), "password", "Mot de passe invalide");
  }

  @Test
  void unIdentifiantMalFormeEstRefuse() throws Exception {
    mvc.perform(put("/api/v1/users/pas-un-uuid").contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isBadRequest());
    verifyNoInteractions(service);
  }
}
