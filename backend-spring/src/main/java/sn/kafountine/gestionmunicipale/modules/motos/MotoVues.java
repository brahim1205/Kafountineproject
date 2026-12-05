package sn.kafountine.gestionmunicipale.modules.motos;

import static sn.kafountine.gestionmunicipale.shared.config.JacksonConfig.iso;
import static sn.kafountine.gestionmunicipale.shared.text.Texte.ouNull;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Instant;
import sn.kafountine.gestionmunicipale.shared.config.JacksonConfig;

/** Réponses de l'API des motos : DTO typés et leur construction à partir des lignes du repository. */
public final class MotoVues {
  private MotoVues() {}

  /** Propriétaire ou conducteur ; `cni` reprend le NIN pour l'interface. */
  public record Personne(String id, String nom, String prenom, String nin, String telephone, String cni) {}

  public record Moto(String id, String matricule, String marque, String modele, Integer annee, String couleur, String proprietaireId,
      String conducteurId, String permis, String statut, String photo, Personne proprietaire, Personne conducteur, boolean enRetard,
      double montantPenalite, String prochainPaiement, String dernierPaiement, long joursRetard, int moisDus, double montantDu,
      @JsonInclude(JsonInclude.Include.NON_NULL) Paiement adhesion) {
    /** La même moto avec le reçu de son droit d'adhésion (réponse de l'enregistrement). */
    public Moto avecAdhesion(Paiement paiement) {
      return new Moto(id, matricule, marque, modele, annee, couleur, proprietaireId, conducteurId, permis, statut, photo, proprietaire, conducteur,
          enRetard, montantPenalite, prochainPaiement, dernierPaiement, joursRetard, moisDus, montantDu, paiement);
    }
  }

  public record Paiement(String id, String motoId, String type, double montant,
      @JsonInclude(JsonInclude.Include.NON_NULL) String reference, String statut, String datePaiement,
      @JsonInclude(JsonInclude.Include.NON_NULL) String mois, @JsonInclude(JsonInclude.Include.NON_NULL) String numeroRecu,
      String agent, String modePaiement, Moto moto) {}

  public record Changement(String id, String role, String ancien, String nouveau, String motif, String par, String date) {}

  private static String orOwner(String conducteur, String proprietaire) {
    return conducteur != null && !conducteur.isEmpty() ? conducteur : proprietaire;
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
    return new Moto(f.id(), f.matricule(), f.marque(), f.modele(), f.annee(), ouNull(f.couleur()), f.proprietaireId(), f.conducteurId(),
        ouNull(f.permis()), f.statut(), ouNull(f.photo()), proprietaire, conducteur, enRetard, MotoReglement.PENALITE_RETARD, iso(prochain),
        iso(f.dernierPaiement()), joursRetard, mois, MotoReglement.montantDu(mois), null);
  }

  /** Paiement avec sa moto. */
  public static Paiement paiement(PaiementMoto p, Instant now) {
    return new Paiement(p.id(), p.motoId(), p.type(), p.montant(), ouNull(p.reference()), p.statut(), iso(p.datePaiement()), ouNull(p.mois()),
        ouNull(p.numeroRecu()), ouNull(p.agent()) != null ? p.agent() : "Agent municipal", p.modePaiement() == null ? "ESPECE" : p.modePaiement(),
        moto(p.moto(), now));
  }

  public static Changement changement(MotoRepository.ChangementTrace c) {
    return new Changement(c.id(), c.role(), c.ancienNom(), c.nouveauNom(), c.motif(), c.parNom(), JacksonConfig.iso(c.createdAt()));
  }
}
