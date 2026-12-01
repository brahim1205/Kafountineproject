package sn.kafountine.gestionmunicipale.modules.motos;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Instant;
import java.util.Map;
import sn.kafountine.gestionmunicipale.shared.config.JacksonConfig;
import sn.kafountine.gestionmunicipale.shared.persistence.Db;

/** Réponses de l'API des motos : DTO typés et leur construction à partir des lignes du repository. */
public final class MotoVues {
  private MotoVues() {}

  /** Propriétaire ou conducteur ; `cni` reprend le NIN pour l'interface. */
  public record Personne(Object id, Object nom, Object prenom, Object nin, Object telephone, Object cni) {}

  public record Moto(Object id, Object matricule, Object marque, Object modele, Object annee, Object couleur, Object proprietaireId,
      Object conducteurId, Object permis, Object statut, Object photo, Personne proprietaire, Personne conducteur, boolean enRetard,
      double montantPenalite, String prochainPaiement, String dernierPaiement, long joursRetard, int moisDus, double montantDu,
      @JsonInclude(JsonInclude.Include.NON_NULL) Paiement adhesion) {
    /** La même moto avec le reçu de son droit d'adhésion (réponse de l'enregistrement). */
    public Moto avecAdhesion(Paiement paiement) {
      return new Moto(id, matricule, marque, modele, annee, couleur, proprietaireId, conducteurId, permis, statut, photo, proprietaire, conducteur,
          enRetard, montantPenalite, prochainPaiement, dernierPaiement, joursRetard, moisDus, montantDu, paiement);
    }
  }

  public record Paiement(Object id, Object motoId, Object type, double montant,
      @JsonInclude(JsonInclude.Include.NON_NULL) Object reference, Object statut, String datePaiement,
      @JsonInclude(JsonInclude.Include.NON_NULL) Object mois, @JsonInclude(JsonInclude.Include.NON_NULL) Object numeroRecu,
      Object agent, Object modePaiement, Moto moto) {}

  public record Changement(Object id, Object role, Object ancien, Object nouveau, Object motif, Object par, String date) {}

  private static Object orOwner(Map<String, Object> row, String driverKey, String ownerKey) {
    Object value = row.get(driverKey);
    return value != null && !value.toString().isEmpty() ? value : row.get(ownerKey);
  }

  private static Object orNull(Object value) {
    return value == null || value.toString().isEmpty() ? null : value;
  }

  private static String iso(Instant instant) {
    return instant == null ? null : JacksonConfig.iso(instant);
  }

  /** Moto vue à l'instant `now` : retard, jours de retard et somme due sont recalculés. */
  public static Moto moto(Map<String, Object> row, Instant now) {
    Instant prochain = Db.date(row, "prochainPaiement");
    boolean marquee = Boolean.TRUE.equals(row.get("enRetard"));
    boolean enRetard = MotoReglement.estEnRetard(marquee, prochain, now);
    long joursRetard = enRetard && prochain != null ? Math.max(0, Math.floorDiv(now.toEpochMilli() - prochain.toEpochMilli(), 86_400_000L)) : 0;
    Personne proprietaire = new Personne(row.get("proprietaireId"), row.get("proprietaireNom"), row.get("proprietairePrenom"),
        row.get("proprietaireNin"), row.get("proprietaireTelephone"), row.get("proprietaireNin"));
    Personne conducteur = row.get("conducteurId") == null || row.get("conducteurId").toString().isEmpty() ? null
        : new Personne(row.get("conducteurId"), orOwner(row, "conducteurNom", "proprietaireNom"), orOwner(row, "conducteurPrenom", "proprietairePrenom"),
            orOwner(row, "conducteurNin", "proprietaireNin"), orOwner(row, "conducteurTelephone", "proprietaireTelephone"),
            orOwner(row, "conducteurNin", "proprietaireNin"));
    // Cotisations échues non payées et somme due (tarif + pénalité par mois), comme dans les statistiques.
    int mois = enRetard ? MotoReglement.moisDus(prochain, marquee, now) : 0;
    // Pénalité fixée par le règlement, quelle que soit la valeur enregistrée sur la moto.
    return new Moto(row.get("id"), row.get("matricule"), row.get("marque"), row.get("modele"), row.get("annee"), orNull(row.get("couleur")),
        row.get("proprietaireId"), row.get("conducteurId"), orNull(row.get("permis")), row.get("statut"), orNull(row.get("photo")),
        proprietaire, conducteur, enRetard, MotoReglement.PENALITE_RETARD, iso(prochain), iso(Db.date(row, "dernierPaiement")), joursRetard, mois,
        MotoReglement.montantDu(mois), null);
  }

  /** Paiement avec sa moto (colonnes de la moto à plat dans la ligne, statut de la moto dans motoStatut). */
  public static Paiement paiement(Map<String, Object> row, Instant now) {
    Map<String, Object> moto = new java.util.LinkedHashMap<>(row);
    moto.put("id", row.get("motoId"));
    moto.put("statut", row.get("motoStatut"));
    return new Paiement(row.get("id"), row.get("motoId"), row.get("type"), Db.num(row, "montant"), orNull(row.get("reference")), row.get("statut"),
        iso(Db.date(row, "datePaiement")), orNull(row.get("mois")), orNull(row.get("numeroRecu")),
        orNull(row.get("agent")) != null ? row.get("agent") : "Agent municipal", row.get("modePaiement") == null ? "ESPECE" : row.get("modePaiement"),
        moto(moto, now));
  }

  public static Changement changement(Map<String, Object> row) {
    return new Changement(row.get("id"), row.get("role"), row.get("ancienNom"), row.get("nouveauNom"), row.get("motif"), row.get("parNom"),
        JacksonConfig.iso(Db.date(row, "createdAt")));
  }
}
