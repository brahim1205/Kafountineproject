package sn.kafountine.gestionmunicipale.modules.incidents;

import java.util.List;
import sn.kafountine.gestionmunicipale.shared.config.JacksonConfig;

/** Réponses de l'API des incidents : DTO typés. */
public final class IncidentVues {
  private IncidentVues() {}

  public record Incident(String id, String source, String lieu, String message, String requestId, String userName, String role, String statut,
      String note, String traitePar, long occurrences, String premiereFois, String derniereFois, String traiteLe) {}

  public record Statistiques(long nouveau, long enCours, long traite, long occurrences24h) {}

  public record Pagination(int page, int limit, long total, long totalPages) {}

  public record Liste(List<Incident> incidents, Statistiques stats, Pagination pagination) {}

  public static Incident incident(IncidentRepository.Incident i) {
    return new Incident(i.id(), i.source(), i.lieu(), i.message(), i.requestId(), i.userName(), i.role(), i.statut(), i.note(), i.traitePar(),
        i.occurrences(), JacksonConfig.iso(i.premiereFois()), JacksonConfig.iso(i.derniereFois()), i.traiteLe() == null ? null : JacksonConfig.iso(i.traiteLe()));
  }
}
