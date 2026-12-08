package sn.kafountine.gestionmunicipale.shared.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

/** Le corps est décodé avant les contrôleurs ; un corps invalide ou trop gros est refusé avec le bon code. */
class BodyParsingTest {
  private final BodyParsing parsing = new BodyParsing(new ObjectMapper());

  private MockHttpServletResponse envoyer(MockHttpServletRequest request) throws Exception {
    MockHttpServletResponse response = new MockHttpServletResponse();
    parsing.bodyParsingFilter().getFilter().doFilter(request, response, new MockFilterChain());
    return response;
  }

  private static MockHttpServletRequest json(String corps) {
    MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/transactions");
    request.setContentType("application/json");
    byte[] octets = corps.getBytes(StandardCharsets.UTF_8);
    request.setContent(octets);
    request.addHeader("content-length", octets.length);
    return request;
  }

  @Test
  void unObjetJsonEstDecode() throws Exception {
    MockHttpServletRequest request = json("{\"montant\": 1500}");
    assertEquals(200, envoyer(request).getStatus());
    assertEquals(1500, ((JsonNode) request.getAttribute(BodyParsing.ATTRIBUTE)).get("montant").asInt());
  }

  @Test
  void unJsonInvalideRecoit400() throws Exception {
    for (String corps : new String[] {"{\"montant\": ", "42", "\"texte\"", "{]"}) {
      MockHttpServletResponse response = envoyer(json(corps));
      assertEquals(400, response.getStatus(), corps);
      assertTrue(response.getContentAsString(StandardCharsets.UTF_8).contains("Corps de requête JSON invalide."), corps);
    }
  }

  @Test
  void unCorpsTropGrosRecoit413() throws Exception {
    MockHttpServletResponse response = envoyer(json("{\"x\":\"" + "a".repeat(10 * 1024 * 1024) + "\"}"));
    assertEquals(413, response.getStatus());
  }

  @Test
  void unFormulaireEstDecode() throws Exception {
    MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/auth/login");
    request.setContentType("application/x-www-form-urlencoded");
    request.setContent("a=1&a=2&b[c]=3".getBytes(StandardCharsets.UTF_8));
    request.addHeader("content-length", 14);
    envoyer(request);
    JsonNode corps = (JsonNode) request.getAttribute(BodyParsing.ATTRIBUTE);
    assertEquals(2, corps.get("a").size());
    assertEquals("3", corps.get("b").get("c").asText());
  }
}
