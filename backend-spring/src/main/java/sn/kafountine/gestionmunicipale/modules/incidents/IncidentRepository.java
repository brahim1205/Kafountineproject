package sn.kafountine.gestionmunicipale.modules.incidents;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import sn.kafountine.gestionmunicipale.shared.persistence.Db;

/** Accès SQL aux incidents techniques ("Incident"). */
public interface IncidentRepository {
  record Occurrence(String id, String signature, String source, String lieu, String message, String requestId, String userId,
      String userName, String role) {}

  /** Incident lu en base : regroupe les erreurs de même signature. */
  record Incident(String id, String source, String lieu, String message, String requestId, String userName, String role, String statut,
      String note, String traitePar, long occurrences, Instant premiereFois, Instant derniereFois, Instant traiteLe) {
    static Incident depuis(Map<String, Object> r) {
      if (r == null) return null;
      return new Incident(Db.str(r, "id"), Db.str(r, "source"), Db.str(r, "lieu"), Db.str(r, "message"), Db.str(r, "requestId"), Db.str(r, "userName"),
          Db.str(r, "role"), Db.str(r, "statut"), Db.str(r, "note"), Db.str(r, "traitePar"), (long) Db.num(r, "occurrences"), Db.date(r, "premiereFois"),
          Db.date(r, "derniereFois"), r.get("traiteLe") == null ? null : Db.date(r, "traiteLe"));
    }
  }

  record Compteurs(long nouveau, long enCours, long traite, long occurrences24h) {}

  /** Prénom et nom d'un utilisateur, null s'il n'existe pas. */
  String nomUtilisateur(String userId);

  /**
   * Ajoute l'occurrence à l'incident de même signature, ou le crée. Un incident traité qui se
   * reproduit redevient nouveau.
   */
  void enregistrer(Occurrence o);

  /** Incidents filtrés : nouveaux, puis en cours, puis traités ; les plus récents d'abord. */
  List<Incident> page(String statut, String source, String search, int limit, long offset);

  long compter(String statut, String source, String search);

  /** Nombre d'incidents par statut et occurrences des dernières 24 heures. */
  Compteurs compteurs();

  Incident parId(String id);

  /** Change le statut et la note ; « traité » enregistre qui et quand, sinon ces champs sont vidés. */
  void changerStatut(String id, String statut, String note, String traitePar);

  /** Supprime les incidents sans occurrence depuis `jours` jours ; renvoie leur nombre. */
  int purger(int jours);
}
