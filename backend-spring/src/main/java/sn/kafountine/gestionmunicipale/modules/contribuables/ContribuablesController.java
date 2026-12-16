package sn.kafountine.gestionmunicipale.modules.contribuables;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.servlet.http.HttpServletRequest;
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
import sn.kafountine.gestionmunicipale.shared.validation.Input;
import sn.kafountine.gestionmunicipale.shared.web.RequestContext;

/** Routes /api/v1/contribuables. */
@RestController
@RequestMapping("/api/v1/contribuables")
public class ContribuablesController {
  private static final String[] TYPES = {"PARTICULIER", "ENTREPRISE", "ASSOCIATION"};
  private final ContribuableService service;

  public ContribuablesController(ContribuableService service) {
    this.service = service;
  }

  @GetMapping("/check-telephone")
  @Roles({"ADMIN", "SUPER_ADMIN", "AGENT", "SERVICE_FINANCES", "ETAT_CIVIL", "REGISSEUR", "QUAI_PECHE"})
  public ResponseEntity<Map<String, Object>> checkTelephone(HttpServletRequest request) {
    Input query = Input.query(request.getParameterMap());
    String telephone = query.str("telephone").trimmed(1, 20, "Téléphone requis").telephone().required();
    query.check();
    return Api.ok(service.checkTelephone(telephone));
  }

  // Le quai de pêche cherche le payeur d'une taxe de passage ou d'un droit du quai.
  @GetMapping
  @Roles({"ADMIN", "SUPER_ADMIN", "AGENT", "SERVICE_FINANCES", "ETAT_CIVIL", "REGISSEUR", "QUAI_PECHE"})
  public ResponseEntity<Map<String, Object>> list(HttpServletRequest request) {
    Input query = Input.query(request.getParameterMap());
    String search = query.str("search").max(100).optional();
    String statut = query.str("statut").oneOf("actif", "inactif").optional();
    int page = query.num("page").integer().min(1).optionalInt(1);
    int limit = query.num("limit").integer().min(1).max(100).optionalInt(20);
    Common.year(query);
    query.check();
    Boolean isActive = "actif".equals(statut) ? Boolean.TRUE : "inactif".equals(statut) ? Boolean.FALSE : null;
    String trimmed = search == null || search.isBlank() ? null : search.trim();
    ContribuableVues.Page result = service.list(trimmed, isActive, page, limit);
    return Api.okWithMeta(result.data(), result.meta());
  }

  /** Email : « » vaut absent ; sinon 5 à 254 caractères et format valide. */
  private static String email(Input input) {
    return input.str("email").trimmed(5, 254, "Email invalide").email("Email invalide").optionalOrEmpty();
  }

  private static String type(Input input) {
    return input.str("typeContribuable").oneOf(TYPES).optional();
  }

  // … et enregistre un mareyeur ou un transporteur encore inconnu (sans pouvoir modifier ni supprimer une fiche).
  @PostMapping
  @Roles({"ADMIN", "SUPER_ADMIN", "AGENT", "ETAT_CIVIL", "REGISSEUR", "QUAI_PECHE"})
  public ResponseEntity<Map<String, Object>> create(@Body JsonNode body) {
    Input input = Input.body(body);
    // Facultatif : tout le monde n'a pas de CNI (un enfant qui retire un extrait, par exemple).
    String nin = input.str("nin").max(30).pieceIdentite().optional();
    String nom = input.str("nom").trimmed(1, 100, "Nom requis").required();
    String prenom = input.str("prenom").trimmed(1, 100, "Prénom requis").required();
    String dateNaiss = input.str("dateNaiss").trimmed(1, 50, "Date de naissance requise").required();
    String lieuNaiss = input.str("lieuNaiss").trimmed(1, 100, "Lieu de naissance requis").required();
    String adresse = input.str("adresse").trimmed(1, 255, "Adresse requise").required();
    String telephone = input.str("telephone").trimmed(1, 20, "Téléphone requis").telephone().required();
    String email = email(input);
    String profession = input.str("profession").max(100).optional();
    String typeContribuable = type(input);
    String zone = input.str("zone").max(100).optional();
    Double montant = input.num("montantImpot").min(0).optional();
    Boolean isActive = input.bool("isActive").optional();
    input.check();
    // Le contrôleur Node ignore un montant nul (0 → valeur par défaut, soit 0).
    return Api.created(service.create(new ContribuableInput(nin, nom, prenom, dateNaiss, lieuNaiss, adresse, telephone, email, profession,
        typeContribuable, zone, montant == null || montant == 0 ? null : montant, isActive)));
  }

  @PutMapping("/{id}")
  @Roles({"ADMIN", "SUPER_ADMIN", "AGENT", "ETAT_CIVIL", "REGISSEUR"})
  public ResponseEntity<Map<String, Object>> update(@PathVariable String id, @Body JsonNode body) {
    Input input = Input.body(body);
    // Un champ absent garde sa valeur ; un champ obligatoire ne peut pas être vidé.
    String nin = input.str("nin").max(30).pieceIdentite().optional();
    String nom = input.str("nom").trimmed(1, 100, "Nom requis").optional();
    String prenom = input.str("prenom").trimmed(1, 100, "Prénom requis").optional();
    String dateNaiss = input.str("dateNaiss").max(50).optional();
    String lieuNaiss = input.str("lieuNaiss").trimmed(1, 100, "Lieu de naissance requis").optional();
    String adresse = input.str("adresse").trimmed(1, 255, "Adresse requise").optional();
    String telephone = input.str("telephone").trimmed(1, 20, "Téléphone requis").telephone().optional();
    String profession = input.str("profession").max(100).optional();
    String zone = input.str("zone").max(100).optional();
    String email = email(input);
    String typeContribuable = type(input);
    Double montantImpot = input.num("montantImpot").min(0).optional();
    Boolean isActive = input.bool("isActive").optional();
    input.check();
    return Api.ok(service.update(id, new ContribuableInput(nin, nom, prenom, dateNaiss, lieuNaiss, adresse, telephone, email, profession,
        typeContribuable, zone, montantImpot, isActive)));
  }

  @DeleteMapping("/{id}")
  @Roles({"ADMIN", "SUPER_ADMIN", "REGISSEUR"})
  public ResponseEntity<Map<String, Object>> delete(@PathVariable String id) {
    service.delete(RequestContext.actor(), id);
    return Api.message("Contribuable supprimé avec succès");
  }
}
