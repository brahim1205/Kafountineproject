package sn.kafountine.gestionmunicipale.modules.formations;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.ArrayList;
import java.util.List;
import sn.kafountine.gestionmunicipale.shared.config.JacksonConfig;

/** Réponses de l'API des formations : DTO typés et leur construction à partir des lignes du repository. */
public final class FormationVues {
  private FormationVues() {}

  public record Formation(String id, String nom, String domaine, String duree, String responsable, double budget, String dateDebut, String dateFin,
      String statut, long nombreInscrits, long nombreCertifies, long tauxReussite, Integer year) {}

  /** Inscription d'un jeune à une formation, avec son assiduité. */
  public record Inscription(String formationId, @JsonInclude(JsonInclude.Include.NON_NULL) String dateInscription, double tauxAssiduite,
      String statutFinal, long presences, long absences) {}

  public record Jeune(String id, String nom, String prenom, String cni, String telephone, String adresse, String niveauEtude, String sexe,
      String dateNaiss, String photo, String createdAt, Integer year, List<Inscription> formations) {}

  public record ParDomaine(String domaine, long nombre, long pourcentage) {}

  public record ParSexe(String sexe, long nombre, long pourcentage) {}

  public record Annee(int annee, int nombre) {}

  public record Statistiques(int totalFormations, long formationsEnCours, long formationsTerminees, int totalJeunes, int totalJeunesFormes,
      long certifies, long totalCertifies, long tauxReussiteGlobal, double budgetTotal, List<ParDomaine> repartitionDomaines,
      List<ParSexe> repartitionSexe, List<Annee> evolutionAnnuelle) {}

  public record Assiduite(long presences, long absences, long tauxAssiduite) {}

  public record Cloture(int inscrits, long certifies, int seuil) {}

  public record Attestation(String numero, String nom, String prenom, String cni, String sexe, String dateNaissance, String formation, String domaine,
      String duree, String responsable, String dateDebut, String dateFin, double tauxAssiduite) {}

  private static boolean present(String value) {
    return value != null && !value.isEmpty();
  }

  public static Formation formation(FormationRepository.Formation f) {
    long inscrits = f.nombreInscrits();
    long certifies = f.nombreCertifies();
    return new Formation(f.id(), f.nom(), f.domaine(), f.duree(), f.responsable(), f.budget(), JacksonConfig.iso(f.dateDebut()),
        JacksonConfig.iso(f.dateFin()), f.statut(), inscrits, certifies, inscrits > 0 ? Math.round((double) certifies / inscrits * 100) : 0, f.year());
  }

  /** Jeune et, s'il en porte une, son inscription (liste modifiable : les inscriptions suivantes s'y ajoutent). */
  public static Jeune jeune(FormationRepository.Jeune j) {
    List<Inscription> formations = new ArrayList<>();
    FormationRepository.Inscription e = j.inscription();
    if (e != null) {
      formations.add(new Inscription(e.formationId(), e.dateInscription() == null ? null : JacksonConfig.iso(e.dateInscription()), e.tauxAssiduite(),
          present(e.statutFinal()) ? e.statutFinal() : "En cours", e.presences(), e.absences()));
    }
    return new Jeune(j.id(), j.nom(), j.prenom(), j.cni(), j.telephone(), j.adresse(), j.niveauEtude(), j.sexe(), JacksonConfig.iso(j.dateNaiss()),
        present(j.photo()) ? j.photo() : null, JacksonConfig.iso(j.createdAt()), j.year(), formations);
  }
}
