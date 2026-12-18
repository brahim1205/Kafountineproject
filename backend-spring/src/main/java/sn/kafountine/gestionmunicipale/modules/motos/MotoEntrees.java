package sn.kafountine.gestionmunicipale.modules.motos;

import static sn.kafountine.gestionmunicipale.shared.validation.Saisie.TROP_LONG;
import static sn.kafountine.gestionmunicipale.shared.validation.Saisie.rogne;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import sn.kafountine.gestionmunicipale.shared.validation.Annee;
import sn.kafountine.gestionmunicipale.shared.validation.DateLisible;
import sn.kafountine.gestionmunicipale.shared.validation.Groupes.Creation;
import sn.kafountine.gestionmunicipale.shared.validation.Identifiant;
import sn.kafountine.gestionmunicipale.shared.validation.ModePaiement;
import sn.kafountine.gestionmunicipale.shared.validation.Montant;
import sn.kafountine.gestionmunicipale.shared.validation.ValeurParmi;

/** Corps des routes /api/v1/motos. */
public final class MotoEntrees {
  private MotoEntrees() {}

  /**
   * Fiche d'une moto, pour la création comme pour la modification : les contraintes du groupe {@link Creation} ne
   * s'appliquent qu'à la création. En modification, un champ absent garde sa valeur.
   */
  public record Moto(
      @NotBlank(groups = Creation.class, message = "Matricule requis") @Size(max = 50, message = TROP_LONG) String matricule,
      @NotBlank(groups = Creation.class, message = "Marque requise") @Size(max = 80, message = TROP_LONG) String marque,
      @NotBlank(groups = Creation.class, message = "Modèle requis") @Size(max = 80, message = TROP_LONG) String modele,
      @NotNull(groups = Creation.class, message = "Entrée invalide : entier attendu")
      @Min(value = 1900, message = "Trop petit : nombre doit être >=1900") @Max(value = 2100, message = "Trop grand : nombre doit être <=2100")
      Integer annee,
      @Size(max = 40, message = TROP_LONG) String couleur,
      @NotNull(groups = Creation.class, message = "Identifiant invalide") @Identifiant String proprietaireId,
      @Identifiant String conducteurId,
      @Size(max = 80, message = TROP_LONG) String permis,
      @Size(max = 40, message = TROP_LONG) String statut,
      @Size(max = 255, message = TROP_LONG) String photo,
      Boolean enRetard,
      @Montant(message = "Valeur positive ou nulle requise") Double montantPenalite,
      @Size(max = 50, message = TROP_LONG) @DateLisible String prochainPaiement,
      @Size(max = 50, message = TROP_LONG) @DateLisible String dernierPaiement,
      @Annee Integer year) {
    public Moto {
      matricule = rogne(matricule);
      marque = rogne(marque);
      modele = rogne(modele);
      couleur = rogne(couleur);
      permis = rogne(permis);
      statut = rogne(statut);
      photo = rogne(photo);
      prochainPaiement = rogne(prochainPaiement);
      dernierPaiement = rogne(dernierPaiement);
    }

    MotoService.MotoInput versEntree() {
      return new MotoService.MotoInput(matricule, marque, modele, annee, couleur, couleur != null, proprietaireId, conducteurId,
          conducteurId != null, permis, permis != null, statut, photo, photo != null, enRetard, montantPenalite, prochainPaiement,
          dernierPaiement, year);
    }
  }

  /** Corps de POST /api/v1/motos/{id}/changement-conducteur. */
  public record ChangementConducteur(@NotNull(message = "Identifiant invalide") @Identifiant String conducteurId) {
    MotoService.MotoInput versEntree() {
      return new MotoService.MotoInput(null, null, null, null, null, false, null, conducteurId, true, null, false, null, null, false, null, null,
          null, null, null);
    }
  }

  /** Corps de POST /api/v1/motos/{id}/changements : nouveau propriétaire ou nouveau conducteur, avec son motif. */
  public record Changement(
      @NotNull(message = "Option invalide : une valeur parmi \"proprietaire\"|\"conducteur\" attendue")
      @ValeurParmi({"proprietaire", "conducteur"}) String type,
      @NotNull(message = "Identifiant invalide") @Identifiant String personneId,
      @Size(max = 50, message = TROP_LONG) String permis,
      @NotNull(message = Changement.MOTIF) @Size(min = 3, message = Changement.MOTIF) @Size(max = 500, message = Changement.MOTIF + " (max 500)")
      String motif) {
    static final String MOTIF = "Précisez le motif du changement";

    public Changement {
      // « » vaut « pas de permis ».
      permis = permis == null || permis.isBlank() ? null : permis.strip();
      motif = rogne(motif);
    }
  }

  /** Corps de POST /api/v1/motos/paiements : cotisation mensuelle ou amende. Le montant vient de la configuration. */
  public record Paiement(
      @NotNull(message = "Identifiant invalide") @Identifiant String motoId,
      @ValeurParmi({"COTISATION", "AMENDE_POLICE"}) String type,
      @Size(max = 120, message = TROP_LONG) String reference,
      @Size(max = 80, message = TROP_LONG) String mois,
      @ModePaiement String modePaiement,
      @Annee Integer year) {
    public Paiement {
      reference = rogne(reference);
      mois = rogne(mois);
    }

    MotoPaiementService.PaymentInput versEntree() {
      return new MotoPaiementService.PaymentInput(motoId, type, reference, mois, year, modePaiement);
    }
  }

  /** Corps de POST /api/v1/motos/paiements/{id}/annuler : le motif reste dans le journal d'audit. */
  public record Annulation(
      @NotNull(message = "Motif requis") @Size(min = 3, message = "Motif requis") @Size(max = 300, message = "Motif requis (max 300)") String motif) {
    public Annulation {
      motif = rogne(motif);
    }
  }
}
