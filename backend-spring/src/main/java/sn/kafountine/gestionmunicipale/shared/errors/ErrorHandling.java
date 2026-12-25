package sn.kafountine.gestionmunicipale.shared.errors;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.async.AsyncRequestNotUsableException;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;
import sn.kafountine.gestionmunicipale.shared.config.Env;
import sn.kafountine.gestionmunicipale.shared.security.AuthUser;
import sn.kafountine.gestionmunicipale.shared.web.RequestContext;

/**
 * Réponses d'erreur : { success: false, message, requestId }. Une erreur du client reçoit son code (400 à 415)
 * et un message clair ; une erreur inattendue reçoit 500 et un message générique, sans détail interne,
 * et laisse une trace (journal et incident) retrouvable par son requestId.
 */
@RestControllerAdvice
public class ErrorHandling {
  private static final ObjectMapper JSON = new ObjectMapper();
  private final JournalIncidents incidents;

  public ErrorHandling(JournalIncidents incidents) {
    this.incidents = incidents;
  }

  public static Map<String, Object> body(AppException error, HttpServletRequest request) {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("success", false);
    body.put("message", error.getMessage());
    if (error.details() != null) body.put("details", error.details());
    body.put("requestId", RequestContext.requestId(request));
    return body;
  }

  /** Écrit l'erreur directement (filtres, qui s'exécutent avant les contrôleurs). */
  public static void write(HttpServletResponse response, HttpServletRequest request, AppException error) throws IOException {
    response.setStatus(error.status());
    response.setContentType("application/json; charset=utf-8");
    response.getWriter().write(JSON.writeValueAsString(body(error, request)));
  }

  @ExceptionHandler(AppException.class)
  public ResponseEntity<Map<String, Object>> app(AppException error, HttpServletRequest request) {
    return ResponseEntity.status(error.status()).body(body(error, request));
  }

  /** Bean Validation d'un DTO ({@code @Body @Valid}) : 400 « Données invalides », un détail par contrainte non respectée. */
  @ExceptionHandler(MethodArgumentNotValidException.class)
  public ResponseEntity<Map<String, Object>> donneesInvalides(MethodArgumentNotValidException error, HttpServletRequest request) {
    return app(AppException.validation("Données invalides", ErreursSaisie.details(error.getBindingResult())), request);
  }

  @ExceptionHandler({NoHandlerFoundException.class, NoResourceFoundException.class})
  public ResponseEntity<Map<String, Object>> notFound(HttpServletRequest request) {
    return app(AppException.notFound("Route non trouvée"), request);
  }

  @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
  public ResponseEntity<Map<String, Object>> methode(HttpServletRequest request) {
    return app(new AppException(405, "Méthode non autorisée"), request);
  }

  @ExceptionHandler(MaxUploadSizeExceededException.class)
  public ResponseEntity<Map<String, Object>> tropVolumineux(HttpServletRequest request) {
    return app(new AppException(413, "Fichier trop volumineux."), request);
  }

  @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
  public ResponseEntity<Map<String, Object>> typeDeContenu(HttpServletRequest request) {
    return app(new AppException(415, "Type de contenu non pris en charge."), request);
  }

  /** Requête mal formée (paramètre manquant ou mal typé, envoi de fichier illisible) : faute du client, pas incident. */
  @ExceptionHandler({MissingServletRequestParameterException.class, MethodArgumentTypeMismatchException.class,
      HttpMessageNotReadableException.class, MultipartException.class})
  public ResponseEntity<Map<String, Object>> requeteInvalide(HttpServletRequest request) {
    return app(AppException.validation("Requête invalide."), request);
  }

  @ExceptionHandler(EmptyResultDataAccessException.class)
  public ResponseEntity<Map<String, Object>> missing(HttpServletRequest request) {
    return app(AppException.notFound("Ressource introuvable"), request);
  }

  /**
   * Client parti en cours de réponse (onglet fermé, page quittée, flux des notifications coupé par le navigateur) :
   * la connexion n'existe plus, il n'y a rien à répondre et ce n'est pas un incident.
   */
  @ExceptionHandler(AsyncRequestNotUsableException.class)
  public void clientParti() {
    // rien à faire : la réponse ne peut plus partir
  }

  @ExceptionHandler(Exception.class)
  public ResponseEntity<Map<String, Object>> internal(Exception error, HttpServletRequest request) {
    AuthUser user = RequestContext.user(request);
    Map<String, Object> log = new LinkedHashMap<>();
    log.put("type", "error");
    log.put("requestId", RequestContext.requestId(request));
    log.put("method", request.getMethod());
    log.put("path", request.getRequestURI());
    log.put("userId", user == null ? null : user.userId());
    log.put("role", user == null ? null : user.role());
    log.put("name", error.getClass().getSimpleName());
    log.put("message", error.getMessage());
    if (!Env.IS_PRODUCTION) {
      java.io.StringWriter trace = new java.io.StringWriter();
      error.printStackTrace(new java.io.PrintWriter(trace));
      log.put("stack", trace.toString());
    }
    try {
      System.err.println(JSON.writeValueAsString(log));
    } catch (IOException ignored) {
      // journalisation impossible : la réponse d'erreur part quand même
    }
    String message = error.getMessage() == null ? error.getClass().getSimpleName() : error.getClass().getSimpleName() + ": " + error.getMessage();
    incidents.enregistrer("serveur", request.getMethod() + " " + request.getRequestURI(), message, RequestContext.requestId(request),
        user == null ? null : user.userId(), user == null ? null : user.role());
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("success", false);
    body.put("message", "Erreur interne du serveur");
    body.put("requestId", RequestContext.requestId(request));
    return ResponseEntity.status(500).body(body);
  }
}
