package sn.kafountine.gestionmunicipale.modules.formations;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import sn.kafountine.gestionmunicipale.shared.persistence.Db;

/** Accès SQL aux formations ("TrainingProgram"), aux jeunes ("YouthProfile") et à leurs inscriptions ("YouthEnrollment"). */
public interface FormationRepository {
  /** Formation de l'année, avec son nombre d'inscrits et de certifiés (0 après une écriture). */
  record Formation(String id, String nom, String domaine, String duree, String responsable, double budget, Instant dateDebut, Instant dateFin,
      String statut, Integer year, long nombreInscrits, long nombreCertifies) {
    static Formation depuis(Map<String, Object> r) {
      if (r == null) return null;
      return new Formation(Db.str(r, "id"), Db.str(r, "nom"), Db.str(r, "domaine"), Db.str(r, "duree"), Db.str(r, "responsable"), Db.num(r, "budget"),
          Db.date(r, "dateDebut"), Db.date(r, "dateFin"), Db.str(r, "statut"), Db.entier(r, "year"), (long) Db.num(r, "nombreInscrits"),
          (long) Db.num(r, "nombreCertifies"));
    }
  }

  /** Valeurs d'une formation à écrire. */
  record Programme(String nom, String domaine, String duree, String responsable, double budget, Instant dateDebut, Instant dateFin,
      String statut, Integer year) {}

  /** Inscription d'un jeune à une formation, avec son assiduité. */
  record Inscription(String id, String formationId, Instant dateInscription, double tauxAssiduite, String statutFinal, long presences,
      long absences, String formationStatut) {
    static Inscription depuis(Map<String, Object> r) {
      if (r == null) return null;
      return new Inscription(Db.str(r, "id"), Db.str(r, "formationId"), Db.date(r, "dateInscription"), Db.num(r, "tauxAssiduite"),
          Db.str(r, "statutFinal"), (long) Db.num(r, "presences"), (long) Db.num(r, "absences"), Db.str(r, "formationStatut"));
    }
  }

  /** Profil d'un jeune et, si la ligne en porte une, l'une de ses inscriptions. */
  record Jeune(String id, String nom, String prenom, String cni, String telephone, String adresse, String niveauEtude, String sexe,
      Instant dateNaiss, String photo, Instant createdAt, Integer year, Inscription inscription) {
    static Jeune depuis(Map<String, Object> r) {
      if (r == null) return null;
      String formationId = Db.str(r, "formationId");
      Inscription inscription = formationId == null || formationId.isEmpty() ? null
          : new Inscription(null, formationId, Db.date(r, "dateInscription"), Db.num(r, "tauxAssiduite"), Db.str(r, "statutFinal"),
              (long) Db.num(r, "presences"), (long) Db.num(r, "absences"), null);
      return new Jeune(Db.str(r, "id"), Db.str(r, "nom"), Db.str(r, "prenom"), Db.str(r, "cni"), Db.str(r, "telephone"), Db.str(r, "adresse"),
          Db.str(r, "niveauEtude"), Db.str(r, "sexe"), Db.date(r, "dateNaiss"), Db.str(r, "photo"), Db.date(r, "createdAt"), Db.entier(r, "year"),
          inscription);
    }
  }

  /** Valeurs d'un profil de jeune à écrire. */
  record Profil(String nom, String prenom, String cni, String telephone, String adresse, String niveauEtude, String sexe, Instant dateNaiss,
      String photo, Integer year) {}

  /** Ce que porte l'attestation d'un jeune pour une formation. */
  record Attestation(String inscriptionId, String statutFinal, double tauxAssiduite, String nom, String prenom, String cni, String sexe,
      Instant dateNaiss, String formation, String domaine, String duree, String responsable, Instant dateDebut, Instant dateFin, Integer year) {}

  record ProgrammeResume(String domaine, String statut, double budget) {}

  // --- Formations --------------------------------------------------------------------------------

  /** Formations de l'année avec leur nombre d'inscrits et de certifiés, les plus récentes d'abord. */
  List<Formation> formations(int year);

  Formation formation(String id);

  /** Formation verrouillée jusqu'à la fin de la transaction (FOR UPDATE), null si elle n'existe pas. */
  Formation verrouillerFormation(String id);

  Formation insererFormation(String id, Programme p);

  Formation modifierFormation(String id, Programme p);

  void supprimerFormation(String id);

  void terminerFormation(String id);

  List<ProgrammeResume> formationsPourStatistiques(int year);

  // --- Jeunes ------------------------------------------------------------------------------------

  List<String> sexeDesJeunes(int year);

  /** Une ligne par jeune et par inscription (jeunes sans inscription compris), les plus récents d'abord. */
  List<Jeune> jeunesEtInscriptions(int year);

  boolean jeuneExiste(String cni, String telephone);

  Jeune insererJeune(String id, Profil p);

  Jeune jeune(String id);

  void supprimerJeune(String id);

  // --- Inscriptions ------------------------------------------------------------------------------

  boolean estInscrit(String jeuneId, String formationId);

  void inscrire(String jeuneId, String formationId);

  /** Inscription verrouillée avec le statut de sa formation (formationStatut), null si absente. */
  Inscription verrouillerInscription(String jeuneId, String formationId);

  void supprimerInscription(String id);

  void enregistrerAssiduite(String id, long presences, long absences, long taux);

  List<Inscription> inscriptionsDeLaFormation(String formationId);

  void enregistrerStatutFinal(String id, String statut);

  /** Statut final de chaque inscription aux formations de l'année. */
  List<String> statutsFinaux(int year);

  /** Inscription avec le jeune et la formation, pour l'attestation ; null si absente. */
  Attestation attestation(String jeuneId, String formationId);
}
