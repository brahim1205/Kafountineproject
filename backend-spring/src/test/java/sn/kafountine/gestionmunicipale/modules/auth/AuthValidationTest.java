package sn.kafountine.gestionmunicipale.modules.auth;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static sn.kafountine.gestionmunicipale.shared.web.ChaineMvc.uneErreur;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import sn.kafountine.gestionmunicipale.shared.web.ChaineMvc;
import sn.kafountine.gestionmunicipale.shared.web.RateLimiter;

/** Bean Validation des corps de /api/v1/auth, et ordre limites puis validation à la connexion. */
class AuthValidationTest {
  private static final String MOT_DE_PASSE = "Mot-de-passe-1!";
  private AuthService auth;
  private RateLimiter limites;
  private MockMvc mvc;

  @BeforeEach
  void preparer() {
    auth = mock(AuthService.class);
    limites = mock(RateLimiter.class);
    mvc = ChaineMvc.pour(new AuthController(auth, limites, ChaineMvc.lectureCorps()));
  }

  private ResultActions envoyer(String route, String json) throws Exception {
    return mvc.perform(post("/api/v1/auth/" + route).contentType(MediaType.APPLICATION_JSON).content(json));
  }

  @Test
  void uneConnexionInvalideEstCompteeAvantDEtreRefusee() throws Exception {
    envoyer("login", "{\"email\": \"pas-un-email\", \"password\": \"" + MOT_DE_PASSE + "\"}").andExpect(uneErreur("email", "Email invalide"));
    // Les trois limites (IP, compte et IP, compte) ont compté la tentative, bien que le corps soit refusé.
    verify(limites, times(3)).check(any(), any(), any(), anyLong(), anyLong(), any(), any());
    verifyNoInteractions(auth);
  }

  @Test
  void laConnexionRefuseUnMotDePasseTropCourtEtUneCleInconnue() throws Exception {
    envoyer("login", "{\"email\": \"agent@mairie.sn\", \"password\": \"court\"}").andExpect(uneErreur("password", "Mot de passe invalide"));
    envoyer("login", "{\"email\": \"agent@mairie.sn\", \"password\": \"" + MOT_DE_PASSE + "\", \"role\": \"SUPER_ADMIN\"}")
        .andExpect(uneErreur("", "Clé non reconnue : \"role\""));
    verifyNoInteractions(auth);
  }

  @Test
  void lEmailDeConnexionEstRogneEtMisEnMinuscules() throws Exception {
    when(auth.login(any(), any())).thenReturn(new AuthService.Tokens(null, "acces", "renouvellement"));
    envoyer("login", "{\"email\": \"  Agent@Mairie.SN \", \"password\": \"" + MOT_DE_PASSE + "\"}").andExpect(status().isOk());
    verify(auth).login(eq("agent@mairie.sn"), eq(MOT_DE_PASSE));
  }

  @Test
  void lesAutresRoutesValidentLeurCorps() throws Exception {
    envoyer("forgot-password", "{}").andExpect(uneErreur("email", "Email invalide"));
    envoyer("change-password", "{\"currentPassword\": \"ancien\", \"newPassword\": \"Court-1!\"}")
        .andExpect(uneErreur("newPassword", "Le nouveau mot de passe doit contenir au moins 12 caractères"));
    envoyer("refresh", "{\"refreshToken\": \"" + "x".repeat(2049) + "\"}")
        .andExpect(uneErreur("refreshToken", "Trop grand : chaîne de caractères doit avoir <=2048 caractères"));
    verifyNoInteractions(auth);
  }
}
