package sn.kafountine.gestionmunicipale.modules.recouvrement;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;
import sn.kafountine.gestionmunicipale.modules.motos.MotoReglement;
import sn.kafountine.gestionmunicipale.shared.audit.Actor;
import sn.kafountine.gestionmunicipale.shared.config.JacksonConfig;
import sn.kafountine.gestionmunicipale.shared.errors.AppException;
import sn.kafountine.gestionmunicipale.shared.http.Api;
import sn.kafountine.gestionmunicipale.shared.persistence.Db;

/** Ce que doivent les contribuables, et la situation complète de chacun. */
@Service
public class RecouvrementService {
  private static final Set<String> VOIT_ETAT_CIVIL = Set.of("SUPER_ADMIN", "ETAT_CIVIL");
  private final RecouvrementRepository recouvrement;

  public RecouvrementService(RecouvrementRepository recouvrement) {
    this.recouvrement = recouvrement;
  }

  private static String nom(Map<String, Object> row) {
    String complet = ((row.get("prenom") == null ? "" : row.get("prenom")) + " " + (row.get("nom") == null ? "" : row.get("nom"))).strip();
    return complet.isEmpty() ? "Non attribuée" : complet;
  }

  private List<Map<String, Object>> lignes(String contribuableId, int limit) {
    List<Map<String, Object>> lignes = new ArrayList<>();
    Instant now = Instant.now();
    for (Map<String, Object> row : recouvrement.motosDues(contribuableId, limit)) {
      Instant echeance = Db.date(row, "prochainPaiement");
      int mois = MotoReglement.moisDus(echeance, Boolean.TRUE.equals(row.get("enRetard")), now);
      lignes.add(Api.map("type", "MOTO", "id", row.get("id"), "reference", row.get("matricule"), "libelle", mois + " mois de cotisation avec pénalité",
          "contribuableId", row.get("proprietaireId"), "contribuable", nom(row), "telephone", row.get("telephone"),
          "montant", MotoReglement.montantDu(mois), "echeance", echeance == null ? null : JacksonConfig.iso(echeance)));
    }
    for (Map<String, Object> row : recouvrement.loyersDus(contribuableId, limit)) {
      lignes.add(Api.map("type", "MARCHE", "id", row.get("id"), "reference", "Place " + row.get("numeroPlace"), "libelle", "Loyer " + row.get("periode"),
          "contribuableId", row.get("occupantId"), "contribuable", nom(row), "telephone", row.get("telephone"), "montant", Db.num(row, "montant"), "echeance", null));
    }
    return lignes;
  }

  public Map<String, Object> impayes(int limit) {
    List<Map<String, Object>> lignes = lignes(null, limit);
    double motos = 0;
    double marche = 0;
    for (Map<String, Object> ligne : lignes) {
      if ("MOTO".equals(ligne.get("type"))) motos += ((Number) ligne.get("montant")).doubleValue();
      else marche += ((Number) ligne.get("montant")).doubleValue();
    }
    return Api.map("total", motos + marche, "montantMotos", motos, "montantMarche", marche, "nombre", lignes.size(), "lignes", lignes);
  }

  public Map<String, Object> situation(Actor actor, String id, int year) {
    Map<String, Object> contribuable = recouvrement.contribuable(id);
    if (contribuable == null) throw AppException.notFound("Contribuable introuvable");
    // Les actes d'état civil restent cloisonnés, comme leurs listes.
    boolean etatCivil = actor.role() != null && VOIT_ETAT_CIVIL.contains(actor.role().toUpperCase(Locale.ROOT));
    List<Map<String, Object>> operations = new ArrayList<>();
    Map<String, Double> parSource = new LinkedHashMap<>();
    double totalPaye = 0;
    for (Map<String, Object> row : recouvrement.paiements(id, year, etatCivil)) {
      double montant = Db.num(row, "montant");
      totalPaye += montant;
      parSource.merge(Db.str(row, "source"), montant, Double::sum);
      operations.add(Api.map("source", row.get("source"), "numero", row.get("numero"), "libelle", row.get("libelle"), "montant", montant,
          "date", JacksonConfig.iso(Db.date(row, "d"))));
    }
    List<Map<String, Object>> impayes = lignes(id, 200);
    double totalDu = impayes.stream().mapToDouble(l -> ((Number) l.get("montant")).doubleValue()).sum();
    return Api.map("contribuable", contribuable, "year", year, "totalPaye", totalPaye, "totalDu", totalDu, "parSource", parSource, "operations", operations, "impayes", impayes);
  }
}
