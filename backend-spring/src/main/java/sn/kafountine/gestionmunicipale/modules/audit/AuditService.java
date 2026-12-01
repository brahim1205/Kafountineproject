package sn.kafountine.gestionmunicipale.modules.audit;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;

/** Journal d'audit (AuditService et PrismaAuditLogRepository côté Node). */
@Service
public class AuditService {

  private final AuditRepository journal;

  public AuditService(AuditRepository journal) {
    this.journal = journal;
  }

  public AuditVues.Journal list(int page, int limit, int year, String search, String module, String status) {
    String filtreModule = module.isEmpty() || module.equals("all") ? null : module;
    String filtreStatut = status.isEmpty() || status.equals("all") ? null : status;
    String filtreRecherche = search.isEmpty() ? null : search;
    List<AuditVues.Entree> logs = new ArrayList<>();
    for (AuditRepository.Entree row : journal.page(year, filtreModule, filtreStatut, filtreRecherche, limit, (long) (page - 1) * limit)) {
      logs.add(AuditVues.entree(row));
    }
    AuditRepository.Compteurs counts = journal.compteurs(year, filtreModule, filtreStatut, filtreRecherche);
    long total = counts.total();
    return new AuditVues.Journal(logs,
        new AuditVues.Statistiques(total, counts.success(), counts.warning(), counts.error()),
        new AuditVues.Pagination(page, limit, total, Math.max(1, (long) Math.ceil((double) total / limit))));
  }

  public String exportCsv(int year) {
    StringBuilder body = new StringBuilder("date,heure,utilisateur,role,action,module,details,statut,ip\n");
    List<String> lines = new ArrayList<>();
    for (AuditRepository.Entree log : journal.annee(year)) {
      Instant at = log.timestamp();
      List<Object> fields = List.of(AuditVues.DATE_FR.format(at), AuditVues.TIME_FR.format(at), str(log.userName()), str(log.role()), str(log.action()),
          str(log.module()), str(log.details()), str(log.status()), log.ipAddress() == null ? "" : log.ipAddress());
      List<String> cells = new ArrayList<>();
      for (Object field : fields) cells.add("\"" + field.toString().replace("\"", "\"\"") + "\"");
      lines.add(String.join(",", cells));
    }
    return body.append(String.join("\n", lines)).append('\n').toString();
  }

  /** String(valeur) en JavaScript : null devient « null ». */
  private static String str(Object value) {
    return value == null ? "null" : value.toString();
  }
}
