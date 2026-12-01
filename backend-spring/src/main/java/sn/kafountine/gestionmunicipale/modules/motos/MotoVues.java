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

  private static String orOwner(String conducteur, String proprietaire) {
    return conducteur != null && !conducteur.isEmpty() ? conducteur : proprietaire;
  }

  private static String orNull(String value) {
    return value == null || value.isEmpty() ? null : value;
  }

  private static String iso(Instant instant) {
    return instant == null ? null : JacksonConfig.iso(instant);
  }

  /** Moto vue à l'instant `now` : retard, jours de retard et somme due sont recalculés. */
  public static Moto moto(MotoFiche f, Instant now) {
    Instant prochain = f.prochainPaiement();
    boolean enRetard = MotoReglement.estEnRetard(f.enRetard(), prochain, now);
    long joursRetard = enRetard && prochain != null ? Math.max(0, Math.floorDiv(now.toEpochMilli() - prochain.toEpochMilli(), 86_400_000L)) : 0;
    MotoFiche.Titulaires t = f.titulaires();
    Personne proprietaire = new Personne(f.proprietaireId(), t.proprietaireNom(), t.proprietairePrenom(), t.proprietaireNin(),
        t.proprietaireTelephone(), t.proprietaireNin());
    Personne conducteur = f.conducteurId() == null || f.conducteurId().isEmpty() ? null
        : new Personne(f.conducteurId(), orOwner(t.conducteurNom(), t.proprietaireNom()), orOwner(t.conducteurPrenom(), t.proprietairePrenom()),
            orOwner(t.conducteurNin(), t.proprietaireNin()), orOwner(t.conducteurTelephone(), t.proprietaireTelephone()),
            orOwner(t.conducteurNin(), t.proprietaireNin()));
    // Cotisations échues non payées et somme due (tarif + pénalité par mois), comme dans les statistiques.
    int mois = enRetard ? MotoReglement.moisDus(prochain, f.enRetard(), now) : 0;
    // Pénalité fixée par le règlement, quelle que soit la valeur enregistrée sur la moto.
    return new Moto(f.id(), f.matricule(), f.marque(), f.modele(), f.annee(), orNull(f.couleur()), f.proprietaireId(), f.conducteurId(),
        orNull(f.permis()), f.statut(), orNull(f.photo()), proprietaire, conducteur, enRetard, MotoReglement.PENALITE_RETARD, iso(prochain),
        iso(f.dernierPaiement()), joursRetard, mois, MotoReglement.montantDu(mois), null);
  }

  /** Paiement avec sa moto. */
  public static Paiement paiement(PaiementMoto p, Instant now) {
    return new Paiement(p.id(), p.motoId(), p.type(), p.montant(), orNull(p.reference()), p.statut(), iso(p.datePaiement()), orNull(p.mois()),
        orNull(p.numeroRecu()), orNull(p.agent()) != null ? p.agent() : "Agent municipal", p.modePaiement() == null ? "ESPECE" : p.modePaiement(),
        moto(p.moto(), now));
  }

  public static Changement changement(Map<String, Object> row) {
    return new Changement(row.get("id"), row.get("role"), row.get("ancienNom"), row.get("nouveauNom"), row.get("motif"), row.get("parNom"),
        JacksonConfig.iso(Db.date(row, "createdAt")));
  }
}
