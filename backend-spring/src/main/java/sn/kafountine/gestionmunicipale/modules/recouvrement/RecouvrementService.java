package sn.kafountine.gestionmunicipale.modules.recouvrement;

import static sn.kafountine.gestionmunicipale.shared.text.Texte.nomComplet;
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

/** Ce que doivent les contribuables, et la situation complète de chacun. */
@Service
public class RecouvrementService implements SuiviImpayes {
  private static final Set<String> VOIT_ETAT_CIVIL = Set.of("SUPER_ADMIN", "ETAT_CIVIL");
  private final RecouvrementRepository recouvrement;

  public RecouvrementService(RecouvrementRepository recouvrement) {
    this.recouvrement = recouvrement;
  }

  private static String nom(String prenom, String nom) {
    String complet = nomComplet(prenom, nom);
    return complet.isEmpty() ? "Non attribuée" : complet;
  }

  private List<RecouvrementVues.Impaye> lignes(String contribuableId, int limit) {
    List<RecouvrementVues.Impaye> lignes = new ArrayList<>();
    Instant now = Instant.now();
    for (RecouvrementRepository.MotoDue row : recouvrement.motosDues(contribuableId, limit)) {
      Instant echeance = row.prochainPaiement();
      int mois = MotoReglement.moisDus(echeance, row.enRetard(), now);
      lignes.add(new RecouvrementVues.Impaye("MOTO", row.id(), row.matricule(), mois + " mois de cotisation avec pénalité",
          row.proprietaireId(), nom(row.prenom(), row.nom()), row.telephone(), MotoReglement.montantDu(mois),
          echeance == null ? null : JacksonConfig.iso(echeance)));
    }
    for (RecouvrementRepository.LoyerDu row : recouvrement.loyersDus(contribuableId, limit)) {
      lignes.add(new RecouvrementVues.Impaye("MARCHE", row.id(), "Place " + row.numeroPlace(), "Loyer " + row.periode(),
          row.occupantId(), nom(row.prenom(), row.nom()), row.telephone(), row.montant(), null));
    }
    return lignes;
  }

  @Override
  public RecouvrementVues.Impayes impayes(int limit) {
    List<RecouvrementVues.Impaye> lignes = lignes(null, limit);
    double motos = 0;
    double marche = 0;
    for (RecouvrementVues.Impaye ligne : lignes) {
      if ("MOTO".equals(ligne.type())) motos += ligne.montant();
      else marche += ligne.montant();
    }
    return new RecouvrementVues.Impayes(motos + marche, motos, marche, lignes.size(), lignes);
  }

  public RecouvrementVues.Situation situation(Actor actor, String id, int year) {
    RecouvrementRepository.Fiche contribuable = recouvrement.contribuable(id);
    if (contribuable == null) throw AppException.notFound("Contribuable introuvable");
    // Les actes d'état civil restent cloisonnés, comme leurs listes.
    boolean etatCivil = actor.role() != null && VOIT_ETAT_CIVIL.contains(actor.role().toUpperCase(Locale.ROOT));
    List<RecouvrementVues.Operation> operations = new ArrayList<>();
    Map<String, Double> parSource = new LinkedHashMap<>();
    double totalPaye = 0;
    for (RecouvrementRepository.Paiement row : recouvrement.paiements(id, year, etatCivil)) {
      double montant = row.montant();
      totalPaye += montant;
      parSource.merge(row.source(), montant, Double::sum);
      operations.add(new RecouvrementVues.Operation(row.source(), row.numero(), row.libelle(), montant, JacksonConfig.iso(row.date())));
    }
    List<RecouvrementVues.Impaye> impayes = lignes(id, 200);
    double totalDu = impayes.stream().mapToDouble(RecouvrementVues.Impaye::montant).sum();
    return new RecouvrementVues.Situation(contribuable, year, totalPaye, totalDu, parSource, operations, impayes);
  }
}
