package sn.kafountine.gestionmunicipale.modules.recouvrement;

import java.time.Instant;
import java.util.List;

/** Requêtes de recouvrement : motos et loyers impayés, paiements d'un contribuable tous modules confondus. */
public interface RecouvrementRepository {
  /** Moto active en retard et son propriétaire. */
  record MotoDue(String id, String matricule, Instant prochainPaiement, boolean enRetard, String proprietaireId, String nom, String prenom,
      String telephone) {}

  /** Loyer de marché non payé et l'occupant de la place. */
  record LoyerDu(String id, double montant, String periode, String numeroPlace, String occupantId, String nom, String prenom, String telephone) {}

  /** Identité d'un contribuable, en tête de sa situation. */
  record Fiche(String id, String nin, String nom, String prenom, String telephone, String adresse, String typeContribuable) {}

  /** Paiement d'un contribuable, tous modules confondus. */
  record Paiement(String source, String numero, String libelle, double montant, Instant date) {}

  /** Motos actives en retard, de l'échéance la plus ancienne à la plus récente ; d'un seul propriétaire si donné. */
  List<MotoDue> motosDues(String proprietaireId, int limit);

  /** Loyers de marché non payés, du plus ancien au plus récent ; d'un seul occupant si donné. */
  List<LoyerDu> loyersDus(String occupantId, int limit);

  Fiche contribuable(String id);

  /**
   * Paiements de l'année d'un contribuable (tickets, motos, marché, urbanisme et, si autorisé, état civil),
   * du plus récent au plus ancien.
   */
  List<Paiement> paiements(String id, int year, boolean avecEtatCivil);
}
