package sn.kafountine.gestionmunicipale.modules.utilisateurs;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import sn.kafountine.gestionmunicipale.shared.web.Body;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import sn.kafountine.gestionmunicipale.shared.http.Api;
import sn.kafountine.gestionmunicipale.shared.security.Roles;
import sn.kafountine.gestionmunicipale.shared.validation.Common;
import sn.kafountine.gestionmunicipale.shared.web.RequestContext;

/** Routes /api/v1/users. */
@RestController
@RequestMapping("/api/v1/users")
public class UtilisateursController {
  private final UtilisateurService service;

  public UtilisateursController(UtilisateurService service) {
    this.service = service;
  }

  @GetMapping
  @Roles({"ADMIN", "SUPER_ADMIN", "REGISSEUR"})
  public ResponseEntity<Map<String, Object>> list(HttpServletRequest request) {
    String search = request.getParameter("search");
    return Api.ok(service.list(search == null ? "" : search, RequestContext.actor().role()));
  }

  /** Seul le super administrateur crée des comptes. */
  @PostMapping
  @Roles({"SUPER_ADMIN"})
  public ResponseEntity<Map<String, Object>> create(@Body @Valid UtilisateurCreation body) {
    return Api.created(service.create(RequestContext.actor(), body.versEntree()));
  }

  @PutMapping("/{id}")
  @Roles({"ADMIN", "SUPER_ADMIN", "REGISSEUR"})
  public ResponseEntity<Map<String, Object>> update(@PathVariable String id, @Body @Valid UtilisateurModification body) {
    return Api.ok(service.update(RequestContext.actor(), Common.id(id), body.versEntree()));
  }

  @DeleteMapping("/{id}")
  @Roles({"ADMIN", "SUPER_ADMIN"})
  public ResponseEntity<Map<String, Object>> delete(@PathVariable String id) {
    return Api.message(service.delete(RequestContext.actor(), Common.id(id)));
  }
}
