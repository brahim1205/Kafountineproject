package sn.kafountine.gestionmunicipale.shared.web;

import static org.hamcrest.Matchers.hasSize;
import static org.mockito.Mockito.mock;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.List;
import org.springframework.http.converter.json.Jackson2ObjectMapperBuilder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultMatcher;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import sn.kafountine.gestionmunicipale.shared.errors.ErrorHandling;
import sn.kafountine.gestionmunicipale.shared.errors.JournalIncidents;

/**
 * Pour les tests de validation d'un contrôleur : la vraie chaîne Spring MVC (filtre de décodage du corps,
 * {@code @Body}, conversion en DTO, Bean Validation, format des erreurs), sans base ni contrôle d'accès.
 */
public final class ChaineMvc {
  private ChaineMvc() {}

  public static MockMvc pour(Object... controleurs) {
    BodyParsing bodyParsing = new BodyParsing(Jackson2ObjectMapperBuilder.json().build());
    List<HandlerMethodArgumentResolver> resolvers = new ArrayList<>();
    bodyParsing.addArgumentResolvers(resolvers);
    return MockMvcBuilders.standaloneSetup(controleurs)
        .addFilters(bodyParsing.bodyParsingFilter().getFilter())
        .setCustomArgumentResolvers(resolvers.toArray(HandlerMethodArgumentResolver[]::new))
        .setControllerAdvice(new ErrorHandling(mock(JournalIncidents.class)))
        .build();
  }

  /** Validation programmatique, comme dans l'application (voir {@link LectureCorps}). */
  public static LectureCorps lectureCorps() {
    return new LectureCorps(Jackson2ObjectMapperBuilder.json().build(), jakarta.validation.Validation.buildDefaultValidatorFactory().getValidator());
  }

  /** Réponse 400 « Données invalides » avec une seule erreur, sur ce champ, avec ce message. */
  public static ResultMatcher uneErreur(String champ, String message) {
    return ResultMatcher.matchAll(
        status().isBadRequest(),
        jsonPath("$.message").value("Données invalides"),
        jsonPath("$.details", hasSize(1)),
        jsonPath("$.details[0].field").value(champ),
        jsonPath("$.details[0].message").value(message));
  }
}
