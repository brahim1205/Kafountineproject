package sn.kafountine.gestionmunicipale.shared.web;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.servlet.http.HttpServletRequest;

/**
 * Lecture du corps JSON tel qu'il est arrivé. Un DTO ne voit pas la différence entre une clé absente et une clé à
 * {@code null} : les deux donnent {@code null}. Quand cette différence a un sens (« null » efface, absent garde la
 * valeur), le contrôleur la demande ici.
 */
public final class CorpsBrut {
  private CorpsBrut() {}

  /** Vrai si le corps contient la clé avec la valeur JSON {@code null}. */
  public static boolean nul(HttpServletRequest request, String cle) {
    return request.getAttribute(BodyParsing.ATTRIBUTE) instanceof JsonNode corps && corps.has(cle) && corps.get(cle).isNull();
  }
}
