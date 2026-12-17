package sn.kafountine.gestionmunicipale.modules.contribuables;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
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

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.http.converter.json.Jackson2ObjectMapperBuilder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import sn.kafountine.gestionmunicipale.shared.errors.ErrorHandling;
import sn.kafountine.gestionmunicipale.shared.errors.JournalIncidents;
import sn.kafountine.gestionmunicipale.shared.web.BodyParsing;

/**
 * Bean Validation des corps de POST et PUT /api/v1/contribuables, par la vraie chaîne Spring MVC (décodage du corps,
 * conversion en DTO, contraintes, format d'erreur), le service étant simulé.
 */
class ContribuablesValidationTest {
  private ContribuableService service;
  private MockMvc mvc;

  @BeforeEach
  void preparer() {
    service = mock(ContribuableService.class);
    BodyParsing bodyParsing = new BodyParsing(Jackson2ObjectMapperBuilder.json().build());
    List<HandlerMethodArgumentResolver> resolvers = new ArrayList<>();
    bodyParsing.addArgumentResolvers(resolvers);
    mvc = MockMvcBuilders.standaloneSetup(new ContribuablesController(service))
        .addFilters(bodyParsing.bodyParsingFilter().getFilter())
        .setCustomArgumentResolvers(resolvers.toArray(HandlerMethodArgumentResolver[]::new))
        .setControllerAdvice(new ErrorHandling(mock(JournalIncidents.class)))
        .build();
  }

  private ResultActions creer(String json) throws Exception {
    return mvc.perform(post("/api/v1/contribuables").contentType(MediaType.APPLICATION_JSON).content(json));
  }

  private ResultActions modifier(String json) throws Exception {
    return mvc.perform(put("/api/v1/contribuables/c-1").contentType(MediaType.APPLICATION_JSON).content(json));
  }

  private static String fiche(String champs) {
    return """
        {"nom": "Diatta", "prenom": "Awa", "dateNaiss": "1990-05-12", "lieuNaiss": "Kafountine",
         "adresse": "Quartier Nord", "telephone": "77 123 45 67"%s}""".formatted(champs.isEmpty() ? "" : ", " + champs);
  }

  /** Une seule erreur, sur ce champ, avec ce message. */
  private void refuse(ResultActions reponse, String champ, String message) throws Exception {
    reponse.andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value("Données invalides"))
        .andExpect(jsonPath("$.details", hasSize(1)))
        .andExpect(jsonPath("$.details[0].field").value(champ))
        .andExpect(jsonPath("$.details[0].message").value(message));
    verifyNoInteractions(service);
  }

  @Test
  void uneFicheValideArriveRogneeAuService() throws Exception {
    creer("""
        {"nom": "  Diatta ", "prenom": "Awa", "dateNaiss": "1990-05-12", "lieuNaiss": "Kafountine", "adresse": "Quartier Nord",
         "telephone": " 77 123 45 67 ", "email": "", "nin": "", "montantImpot": 0, "typeContribuable": "PARTICULIER"}""")
        .andExpect(status().isCreated());
    ArgumentCaptor<ContribuableInput> entree = ArgumentCaptor.forClass(ContribuableInput.class);
    verify(service).create(entree.capture());
    assertEquals("Diatta", entree.getValue().nom());
    assertEquals("77 123 45 67", entree.getValue().telephone());
    assertNull(entree.getValue().email(), "« » vaut « pas d'email »");
    assertNull(entree.getValue().montantImpot(), "un impôt nul vaut « non renseigné »");
  }

  @Test
  void lesChampsObligatoiresManquantsSontTousSignalesDansLOrdreDeLaFiche() throws Exception {
    creer("{}").andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.details[*].field").value(contains("nom", "prenom", "dateNaiss", "lieuNaiss", "adresse", "telephone")))
        .andExpect(jsonPath("$.details[*].message").value(contains("Nom requis", "Prénom requis", "Date de naissance requise",
            "Lieu de naissance requis", "Adresse requise", "Téléphone requis")));
    verifyNoInteractions(service);
  }

  @Test
  void unNomFaitDEspacesEstUnNomVide() throws Exception {
    refuse(creer(fiche("").replace("\"Diatta\"", "\"   \"")), "nom", "Nom requis");
  }

  @Test
  void lesTextesTropLongsSontRefuses() throws Exception {
    refuse(creer(fiche("").replace("\"Diatta\"", "\"" + "a".repeat(101) + "\"")), "nom", "Nom requis (max 100)");
    refuse(creer(fiche("\"zone\": \"" + "z".repeat(101) + "\"")), "zone", "Trop grand : chaîne de caractères doit avoir <=100 caractères");
  }

  @Test
  void lesContraintesPersonnaliseesSAppliquent() throws Exception {
    refuse(creer(fiche("").replace("77 123 45 67", "pas un numéro")), "telephone", "Numéro de téléphone invalide");
    refuse(creer(fiche("\"nin\": \"AB\"")), "nin", "Numéro de pièce d'identité invalide");
    refuse(creer(fiche("\"email\": \"awa@\"")), "email", "Email invalide");
    refuse(creer(fiche("\"typeContribuable\": \"AUTRE\"")), "typeContribuable",
        "Option invalide : une valeur parmi \"PARTICULIER\"|\"ENTREPRISE\"|\"ASSOCIATION\" attendue");
    refuse(creer(fiche("\"montantImpot\": -1")), "montantImpot", "Trop petit : nombre doit être >=0");
    refuse(creer(fiche("\"montantImpot\": \"NaN\"")), "montantImpot", "Entrée invalide : nombre attendu");
  }

  @Test
  void unMauvaisTypeEstRefuseSansConversion() throws Exception {
    refuse(creer(fiche("").replace("\"Diatta\"", "12")), "nom", "Entrée invalide : chaîne de caractères attendu, nombre reçu");
    refuse(creer(fiche("\"isActive\": \"true\"")), "isActive", "Entrée invalide : booléen attendu, chaîne de caractères reçu");
    refuse(creer(fiche("\"montantImpot\": \"beaucoup\"")), "montantImpot", "Entrée invalide : nombre attendu, chaîne de caractères reçu");
  }

  @Test
  void unMontantEcritEnTexteResteAccepte() throws Exception {
    creer(fiche("\"montantImpot\": \"2500\"")).andExpect(status().isCreated());
    ArgumentCaptor<ContribuableInput> entree = ArgumentCaptor.forClass(ContribuableInput.class);
    verify(service).create(entree.capture());
    assertEquals(2500.0, entree.getValue().montantImpot());
  }

  @Test
  void lesClesInconnuesSontRefusees() throws Exception {
    refuse(creer(fiche("\"role\": \"SUPER_ADMIN\", \"id\": \"x\"")), "", "Clés non reconnues : \"role\", \"id\"");
  }

  @Test
  void leCorpsDoitEtreUnObjet() throws Exception {
    refuse(creer("[]"), "", "Entrée invalide : objet attendu, tableau reçu");
  }

  @Test
  void enModificationUnChampAbsentGardeSaValeur() throws Exception {
    modifier("{\"adresse\": \"Quartier Sud\"}").andExpect(status().isOk());
    ArgumentCaptor<ContribuableInput> entree = ArgumentCaptor.forClass(ContribuableInput.class);
    verify(service).update(eq("c-1"), entree.capture());
    assertEquals("Quartier Sud", entree.getValue().adresse());
    assertNull(entree.getValue().nom());
  }

  @Test
  void enModificationUnChampObligatoireNePeutPasEtreVide() throws Exception {
    String[][] champs = {{"nom", "Nom requis"}, {"prenom", "Prénom requis"}, {"lieuNaiss", "Lieu de naissance requis"},
        {"adresse", "Adresse requise"}, {"telephone", "Téléphone requis"}};
    for (String[] champ : champs) refuse(modifier("{\"" + champ[0] + "\": \"  \"}"), champ[0], champ[1]);
  }

  @Test
  void enModificationUnNinVideEstTransmisPourEtreEfface() throws Exception {
    modifier("{\"nin\": \"\"}").andExpect(status().isOk());
    ArgumentCaptor<ContribuableInput> entree = ArgumentCaptor.forClass(ContribuableInput.class);
    verify(service).update(eq("c-1"), entree.capture());
    assertEquals("", entree.getValue().nin());
  }

  @Test
  void sansCorpsLaModificationNeChangeRien() throws Exception {
    mvc.perform(put("/api/v1/contribuables/c-1")).andExpect(status().isOk());
    verify(service).update(eq("c-1"), any(ContribuableInput.class));
  }
}
