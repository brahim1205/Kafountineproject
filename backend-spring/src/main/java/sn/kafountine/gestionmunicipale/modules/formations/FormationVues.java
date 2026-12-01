package sn.kafountine.gestionmunicipale.modules.formations;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import sn.kafountine.gestionmunicipale.shared.config.JacksonConfig;
import sn.kafountine.gestionmunicipale.shared.persistence.Db;

/** Réponses de l'API des formations : DTO typés et leur construction à partir des lignes du repository. */
public final class FormationVues {
  private FormationVues() {}

  public record Formation(Object id, Object nom, Object domaine, Object duree, Object responsable, double budget, String dateDebut, String dateFin,
      Object statut, long nombreInscrits, long nombreCertifies, long tauxReussite, Object year) {}

  /** Inscription d'un jeune à une formation, avec son assiduité. */
  public record Inscription(Object formationId, @JsonInclude(JsonInclude.Include.NON_NULL) String dateInscription, double tauxAssiduite,
      Object statutFinal, long presences, long absences) {}

  public record Jeune(Object id, Object nom, Object prenom, Object cni, Object telephone, Object adresse, Object niveauEtude, Object sexe,
      String dateNaiss, Object photo, String createdAt, Object year, List<Inscription> formations) {}

  public record ParDomaine(String domaine, long nombre, long pourcentage) {}

  public record ParSexe(String sexe, long nombre, long pourcentage) {}

  public record Annee(int annee, int nombre) {}

  public record Statistiques(int totalFormations, long formationsEnCours, long formationsTerminees, int totalJeunes, int totalJeunesFormes,
      long certifies, long totalCertifies, long tauxReussiteGlobal, double budgetTotal, List<ParDomaine> repartitionDomaines,
      List<ParSexe> repartitionSexe, List<Annee> evolutionAnnuelle) {}

  public record Assiduite(long presences, long absences, long tauxAssiduite) {}

  public record Cloture(int inscrits, long certifies, int seuil) {}

  public record Attestation(String numero, Object nom, Object prenom, Object cni, Object sexe, String dateNaissance, Object formation, Object domaine,
      Object duree, Object responsable, String dateDebut, String dateFin, double tauxAssiduite) {}

  private static boolean present(String value) {
    return value != null && !value.isEmpty();
  }

  public static Formation formation(Map<String, Object> row) {
    long inscrits = (long) Db.num(row, "nombreInscrits");
    long certifies = (long) Db.num(row, "nombreCertifies");
    return new Formation(row.get("id"), row.get("nom"), row.get("domaine"), row.get("duree"), row.get("responsable"), Db.num(row, "budget"),
        JacksonConfig.iso(Db.date(row, "dateDebut")), JacksonConfig.iso(Db.date(row, "dateFin")), row.get("statut"), inscrits, certifies,
        inscrits > 0 ? Math.round((double) certifies / inscrits * 100) : 0, row.get("year"));
  }

  /** Jeune et, si la ligne en porte une, son inscription (liste modifiable : les inscriptions suivantes s'y ajoutent). */
  public static Jeune jeune(Map<String, Object> row) {
    List<Inscription> formations = new ArrayList<>();
    if (present(Db.str(row, "formationId"))) {
      Instant inscription = Db.date(row, "dateInscription");
      formations.add(new Inscription(row.get("formationId"), inscription == null ? null : JacksonConfig.iso(inscription), Db.num(row, "tauxAssiduite"),
          present(Db.str(row, "statutFinal")) ? row.get("statutFinal") : "En cours", (long) Db.num(row, "presences"), (long) Db.num(row, "absences")));
    }
    return new Jeune(row.get("id"), row.get("nom"), row.get("prenom"), row.get("cni"), row.get("telephone"), row.get("adresse"), row.get("niveauEtude"),
        row.get("sexe"), JacksonConfig.iso(Db.date(row, "dateNaiss")), present(Db.str(row, "photo")) ? row.get("photo") : null,
        JacksonConfig.iso(Db.date(row, "createdAt")), row.get("year"), formations);
  }
}
