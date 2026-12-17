package sn.kafountine.gestionmunicipale.shared.web;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.io.InputStream;
import java.lang.annotation.Annotation;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Conventions;
import org.springframework.core.MethodParameter;
import org.springframework.validation.annotation.ValidationAnnotationUtils;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import sn.kafountine.gestionmunicipale.shared.errors.AppException;
import sn.kafountine.gestionmunicipale.shared.errors.ErrorHandling;

/**
 * Décode le corps JSON ou formulaire (10 Mo au plus) avant l'authentification et la protection CSRF.
 * Un JSON invalide, ou qui n'est ni objet ni tableau, reçoit 400 ; un corps trop gros, 413.
 * Le corps est lu ici, une seule fois : un contrôleur le reçoit par {@link Body} (et non {@code @RequestBody}),
 * soit en JsonNode, soit en DTO validé ({@code @Body @Valid MonDto dto}).
 */
@Configuration
public class BodyParsing implements WebMvcConfigurer {
  public static final String ATTRIBUTE = "kafountine.body";
  private static final long LIMIT = 10L * 1024 * 1024;
  private final ObjectMapper mapper;
  private final LiaisonCorps liaison;

  public BodyParsing(ObjectMapper mapper) {
    this.mapper = mapper;
    this.liaison = new LiaisonCorps(mapper);
  }

  private static String mediaType(HttpServletRequest request) {
    String contentType = request.getContentType();
    if (contentType == null) return "";
    int semicolon = contentType.indexOf(';');
    return (semicolon < 0 ? contentType : contentType.substring(0, semicolon)).strip().toLowerCase(Locale.ROOT);
  }

  /** Corps présent : en-tête Transfer-Encoding, ou Content-Length numérique. */
  private static boolean hasBody(HttpServletRequest request) {
    if (request.getHeader("transfer-encoding") != null) return true;
    String length = request.getHeader("content-length");
    if (length == null) return false;
    try {
      Long.parseLong(length.strip());
      return true;
    } catch (NumberFormatException e) {
      return false;
    }
  }

  private static String read(HttpServletRequest request) throws IOException {
    try (InputStream in = request.getInputStream()) {
      byte[] bytes = in.readNBytes((int) LIMIT + 1);
      if (bytes.length > LIMIT) throw new AppException(413, "Requête trop volumineuse.");
      return new String(bytes, StandardCharsets.UTF_8);
    }
  }

  private static AppException jsonInvalide() {
    return AppException.validation("Corps de requête JSON invalide.");
  }

  private JsonNode parseJson(String text) {
    String trimmed = text.strip();
    if (trimmed.isEmpty()) return JsonNodeFactory.instance.objectNode();
    // Seuls un objet ou un tableau JSON sont acceptés.
    if (trimmed.charAt(0) != '{' && trimmed.charAt(0) != '[') throw jsonInvalide();
    try {
      return mapper.readTree(trimmed);
    } catch (IOException e) {
      throw jsonInvalide();
    }
  }

  /** Formulaire encodé : a=1, a=1&a=2 (tableau), a[b]=1 (objet), a[]=1 (tableau). */
  static ObjectNode parseForm(String text) {
    ObjectNode root = JsonNodeFactory.instance.objectNode();
    if (text.isEmpty()) return root;
    for (String pair : text.split("&")) {
      if (pair.isEmpty()) continue;
      int eq = pair.indexOf('=');
      String key = URLDecoder.decode(eq < 0 ? pair : pair.substring(0, eq), StandardCharsets.UTF_8);
      String value = eq < 0 ? "" : URLDecoder.decode(pair.substring(eq + 1), StandardCharsets.UTF_8);
      int bracket = key.indexOf('[');
      if (bracket > 0 && key.endsWith("]")) {
        String base = key.substring(0, bracket);
        String inner = key.substring(bracket + 1, key.length() - 1);
        if (inner.isEmpty()) {
          JsonNode existing = root.get(base);
          ArrayNode array = existing instanceof ArrayNode a ? a : root.putArray(base);
          array.add(value);
        } else {
          JsonNode existing = root.get(base);
          ObjectNode object = existing instanceof ObjectNode o ? o : root.putObject(base);
          object.put(inner, value);
        }
        continue;
      }
      JsonNode existing = root.get(key);
      if (existing == null) {
        root.put(key, value);
      } else if (existing instanceof ArrayNode array) {
        array.add(value);
      } else {
        ArrayNode array = root.putArray(key);
        array.add(existing);
        array.add(value);
      }
    }
    return root;
  }

  @Bean
  public FilterRegistrationBean<OncePerRequestFilter> bodyParsingFilter() {
    OncePerRequestFilter filter = new OncePerRequestFilter() {
      @Override
      protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain) throws ServletException, IOException {
        String type = mediaType(request);
        JsonNode body = JsonNodeFactory.instance.objectNode();
        if (hasBody(request) && (type.equals("application/json") || type.equals("application/x-www-form-urlencoded"))) {
          try {
            String text = read(request);
            body = type.equals("application/json") ? parseJson(text) : parseForm(text);
          } catch (AppException e) {
            ErrorHandling.write(response, request, e);
            return;
          } catch (IOException e) {
            ErrorHandling.write(response, request, AppException.validation("Corps de requête illisible."));
            return;
          }
        }
        request.setAttribute(ATTRIBUTE, body);
        chain.doFilter(request, response);
      }
    };
    FilterRegistrationBean<OncePerRequestFilter> registration = new FilterRegistrationBean<>(filter);
    registration.setOrder(3);
    return registration;
  }

  @Override
  public void addArgumentResolvers(List<HandlerMethodArgumentResolver> resolvers) {
    resolvers.add(new HandlerMethodArgumentResolver() {
      @Override
      public boolean supportsParameter(MethodParameter parameter) {
        return parameter.hasParameterAnnotation(Body.class);
      }

      @Override
      public Object resolveArgument(MethodParameter parameter, ModelAndViewContainer container, NativeWebRequest webRequest, WebDataBinderFactory binderFactory)
          throws Exception {
        Object attribute = webRequest.getAttribute(ATTRIBUTE, NativeWebRequest.SCOPE_REQUEST);
        JsonNode body = attribute instanceof JsonNode node ? node : JsonNodeFactory.instance.objectNode();
        if (JsonNode.class.isAssignableFrom(parameter.getParameterType())) return body;
        // DTO : conversion, puis Bean Validation si le paramètre porte @Valid ou @Validated (comme @RequestBody).
        Object dto = liaison.convertir(body, parameter.getParameterType());
        WebDataBinder binder = binderFactory.createBinder(webRequest, dto, Conventions.getVariableNameForParameter(parameter));
        for (Annotation annotation : parameter.getParameterAnnotations()) {
          Object[] hints = ValidationAnnotationUtils.determineValidationHints(annotation);
          if (hints != null) {
            binder.validate(hints);
            break;
          }
        }
        if (binder.getBindingResult().hasErrors()) throw new MethodArgumentNotValidException(parameter, binder.getBindingResult());
        return dto;
      }
    });
  }
}
