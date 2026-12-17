package sn.kafountine.gestionmunicipale.modules.quaipeche;

import static sn.kafountine.gestionmunicipale.shared.validation.Groupes.NON_MODIFIABLE;
import static sn.kafountine.gestionmunicipale.shared.validation.Saisie.TROP_LONG;
import static sn.kafountine.gestionmunicipale.shared.validation.Saisie.rogne;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Null;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import sn.kafountine.gestionmunicipale.shared.validation.Annee;
import sn.kafountine.gestionmunicipale.shared.validation.Groupes.Creation;
import sn.kafountine.gestionmunicipale.shared.validation.Groupes.Modification;
import sn.kafountine.gestionmunicipale.shared.validation.Identifiant;
import sn.kafountine.gestionmunicipale.shared.validation.Montant;
import sn.kafountine.gestionmunicipale.shared.validation.NumeroTelephone;
import sn.kafountine.gestionmunicipale.shared.validation.PieceIdentite;

/**
 * Corps des fiches du quai de pêche, un record par collection, pour la création comme pour la modification. Les
 * contraintes du groupe {@link Creation} (champs obligatoires) ne s'appliquent qu'à la création ; celles du groupe
 * {@link Modification} refusent en modification un champ qui ne se modifie plus. Un champ null est absent : à la
 * création il prend sa valeur par défaut, en modification il garde sa valeur actuelle.
 */
public final class QuaiPecheEntrees {
  private QuaiPecheEntrees() {}

  public record Pecheur(
      @NotBlank(groups = Creation.class, message = "Nom requis") @Size(min = 1, message = "Nom requis")
      @Size(max = 100, message = "Nom requis (max 100)") String nom,
      @NotBlank(groups = Creation.class, message = "Prénom requis") @Size(min = 1, message = "Prénom requis")
      @Size(max = 100, message = "Prénom requis (max 100)") String prenom,
      @Size(max = 20, message = TROP_LONG) @NumeroTelephone String telephone,
      @Size(max = 30, message = TROP_LONG) @PieceIdentite String nin,
      @Size(max = 255, message = TROP_LONG) String adresse,
      @Size(max = 40, message = TROP_LONG) String statut,
      @Annee Integer year) {
    public Pecheur {
      nom = rogne(nom);
      prenom = rogne(prenom);
      telephone = rogne(telephone);
      nin = rogne(nin);
      adresse = rogne(adresse);
      statut = rogne(statut);
    }
  }

  public record Embarcation(
      @NotBlank(groups = Creation.class, message = "Nom requis") @Size(min = 1, message = "Nom requis")
      @Size(max = 120, message = "Nom requis (max 120)") String nom,
      @NotBlank(groups = Creation.class, message = "Immatriculation requise") @Size(min = 1, message = "Immatriculation requise")
      @Size(max = 60, message = "Immatriculation requise (max 60)") String immatriculation,
      @NotBlank(groups = Creation.class, message = "Type requis") @Size(min = 1, message = "Type requis")
      @Size(max = 80, message = "Type requis (max 80)") String type,
      @Montant(message = "Valeur positive ou nulle requise") Double taille,
      @Size(max = 120, message = TROP_LONG) String moteur,
      @Size(max = 40, message = TROP_LONG) String statut,
      @Identifiant String pecheurId,
      @Annee Integer year) {
    public Embarcation {
      nom = rogne(nom);
      immatriculation = rogne(immatriculation);
      type = rogne(type);
      moteur = rogne(moteur);
      statut = rogne(statut);
    }
  }

  /** Dépôt de poisson. Le pêcheur et l'année sont fixés à la création. */
  public record Commission(
      @NotNull(groups = Creation.class, message = "Identifiant invalide") @Null(groups = Modification.class, message = NON_MODIFIABLE)
      @Identifiant String pecheurId,
      @NotNull(groups = Creation.class, message = "Valeur positive requise") @Positive(message = "Valeur positive requise") Double poids,
      @NotBlank(groups = Creation.class, message = "Type de poisson requis") @Size(max = 120, message = "Type de poisson requis (max 120)")
      String typePoisson,
      Double temperatura,
      @Size(max = 500, message = TROP_LONG) String observations,
      @Size(max = 40, message = TROP_LONG) String statut,
      @Null(groups = Modification.class, message = NON_MODIFIABLE) @Annee Integer year) {
    public Commission {
      typePoisson = rogne(typePoisson);
      observations = rogne(observations);
      statut = rogne(statut);
    }
  }

  public record Camion(
      @NotBlank(groups = Creation.class, message = "Immatriculation requise") @Size(min = 1, message = "Immatriculation requise")
      @Size(max = 60, message = "Immatriculation requise (max 60)") String immatriculation,
      @NotBlank(groups = Creation.class, message = "Marque requise") @Size(min = 1, message = "Marque requise")
      @Size(max = 80, message = "Marque requise (max 80)") String marque,
      @Size(max = 80, message = TROP_LONG) String modele,
      @Montant(message = "Valeur positive ou nulle requise") Double capacite,
      @Size(max = 120, message = TROP_LONG) String chauffeur,
      @Size(max = 20, message = TROP_LONG) @NumeroTelephone String telephone,
      @Size(max = 40, message = TROP_LONG) String statut,
      @Annee Integer year) {
    public Camion {
      immatriculation = rogne(immatriculation);
      marque = rogne(marque);
      modele = rogne(modele);
      chauffeur = rogne(chauffeur);
      telephone = rogne(telephone);
      statut = rogne(statut);
    }
  }

  /** Chargement d'un camion. Le camion et l'année sont fixés à la création ; un poids de 0 veut dire « camion vide ». */
  public record Expedition(
      @NotNull(groups = Creation.class, message = "Identifiant invalide") @Null(groups = Modification.class, message = NON_MODIFIABLE)
      @Identifiant String camionId,
      @NotNull(groups = Creation.class, message = "Poids positif ou nul requis (0 : camion vide)")
      @Montant(message = "Poids positif ou nul requis (0 : camion vide)") Double poids,
      @Size(max = 120, message = TROP_LONG) String destination,
      @Montant(message = "Valeur positive ou nulle requise") Double montant,
      @Size(max = 40, message = TROP_LONG) String statut,
      @Size(max = 500, message = TROP_LONG) String observations,
      @Null(groups = Modification.class, message = NON_MODIFIABLE) @Annee Integer year) {
    public Expedition {
      destination = rogne(destination);
      statut = rogne(statut);
      observations = rogne(observations);
    }
  }
}
