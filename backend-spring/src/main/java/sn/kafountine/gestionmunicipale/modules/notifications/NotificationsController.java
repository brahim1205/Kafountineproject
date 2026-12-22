package sn.kafountine.gestionmunicipale.modules.notifications;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Map;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import sn.kafountine.gestionmunicipale.shared.http.Api;
import sn.kafountine.gestionmunicipale.shared.security.Authenticated;
import sn.kafountine.gestionmunicipale.shared.security.Roles;
import sn.kafountine.gestionmunicipale.shared.validation.Common;
import sn.kafountine.gestionmunicipale.shared.validation.Input;
import sn.kafountine.gestionmunicipale.shared.web.RequestContext;

/** Routes /api/v1/notifications et /api/v1/years. */
@RestController
public class NotificationsController {
  private final NotificationService service;
  private final NotificationFlux flux;

  public NotificationsController(NotificationService service, NotificationFlux flux) {
    this.service = service;
    this.flux = flux;
  }

  /** Flux en temps réel : un évènement « notification » dès qu'une notification arrive pour le compte connecté. */
  @GetMapping(value = "/api/v1/notifications/flux", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
  @Authenticated
  public SseEmitter flux(HttpServletResponse response) {
    // Ni mise en tampon par nginx, ni mise en cache : chaque évènement part aussitôt.
    response.setHeader("X-Accel-Buffering", "no");
    response.setHeader("Cache-Control", "no-cache");
    return flux.abonner(RequestContext.user().userId());
  }

  /** Notifications de l'année (par défaut l'année en cours), 50 au plus par défaut. */
  @GetMapping("/api/v1/notifications")
  @Authenticated
  public ResponseEntity<Map<String, Object>> list(HttpServletRequest request) {
    Input query = Input.query(request.getParameterMap());
    Integer year = Common.year(query);
    int limit = query.num("limit").integer().min(1).max(500).optionalInt(50);
    query.check();
    return Api.ok(service.list(Common.yearOrCurrent(year == null || year == 0 ? null : year), limit, RequestContext.user().userId()));
  }

  @PatchMapping("/api/v1/notifications/{id}/read")
  @Authenticated
  public ResponseEntity<Map<String, Object>> markRead(@PathVariable String id) {
    service.markRead(Common.id(id), RequestContext.user().userId());
    return Api.message("Mise à jour effectuée");
  }

  @PatchMapping("/api/v1/notifications/read-all")
  @Authenticated
  public ResponseEntity<Map<String, Object>> markAllRead(HttpServletRequest request) {
    service.markAllRead(Common.yearQuery(request.getParameterMap()), RequestContext.user().userId());
    return Api.message("Mise à jour effectuée");
  }

  @GetMapping("/api/v1/years")
  @Authenticated
  public ResponseEntity<Map<String, Object>> years(HttpServletRequest request) {
    Common.yearQuery(request.getParameterMap());
    return Api.ok(service.listYears());
  }

  @GetMapping("/api/v1/years/current")
  @Authenticated
  public ResponseEntity<Map<String, Object>> currentYear() {
    return Api.ok(service.currentYear());
  }

  @PostMapping("/api/v1/years/auto-create")
  @Roles({"ADMIN", "SUPER_ADMIN"})
  public ResponseEntity<Map<String, Object>> openCurrentYear() {
    return Api.created(service.openCurrentYear(RequestContext.actor()));
  }
}
