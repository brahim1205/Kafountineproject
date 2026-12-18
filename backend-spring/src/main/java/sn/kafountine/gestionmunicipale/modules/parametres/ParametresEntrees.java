package sn.kafountine.gestionmunicipale.modules.parametres;

import static sn.kafountine.gestionmunicipale.shared.validation.Saisie.TROP_LONG;
import static sn.kafountine.gestionmunicipale.shared.validation.Saisie.rogne;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import sn.kafountine.gestionmunicipale.shared.validation.Groupes.Creation;
import sn.kafountine.gestionmunicipale.shared.validation.Montant;

/**
 * Corps des routes /api/v1/settings. Un même record sert à créer et à modifier un tarif ou une pénalité : les
 * contraintes du groupe {@link Creation} (champs obligatoires) ne s'appliquent qu'à la création. En modification, un
 * champ absent garde sa valeur.
 */
public final class ParametresEntrees {
  static final String POSITIF = "Valeur positive ou nulle requise";

  private ParametresEntrees() {}

  public record Tarif(
      @NotBlank(groups = Creation.class, message = "Catégorie requise") @Size(max = 100, message = TROP_LONG) String categorie,
      @NotBlank(groups = Creation.class, message = "Nom requis") @Size(max = 120, message = TROP_LONG) String nom,
      @NotNull(groups = Creation.class, message = POSITIF) @Montant(message = POSITIF) Double montant,
      @NotBlank(groups = Creation.class, message = "Unité requise") @Size(max = 80, message = TROP_LONG) String unite,
      @Size(max = 255, message = TROP_LONG) String description,
      Boolean actif) {
    public Tarif {
      categorie = rogne(categorie);
      nom = rogne(nom);
      unite = rogne(unite);
      description = rogne(description);
    }

    ParametresService.TariffInput versEntree() {
      return new ParametresService.TariffInput(categorie, nom, montant, unite, description, description != null, actif);
    }
  }

  public record Penalite(
      @NotBlank(groups = Creation.class, message = "Type requis") @Size(max = 120, message = TROP_LONG) String type,
      @Size(max = 255, message = TROP_LONG) String description,
      @NotNull(groups = Creation.class, message = POSITIF) @Montant(message = POSITIF) Double montant,
      @NotBlank(groups = Creation.class, message = "Délai requis") @Size(max = 120, message = TROP_LONG) String delai,
      Boolean actif) {
    public Penalite {
      type = rogne(type);
      description = rogne(description);
      delai = rogne(delai);
    }

    ParametresService.PenaltyInput versEntree() {
      return new ParametresService.PenaltyInput(type, description, description != null, montant, delai, actif);
    }
  }

  /** Corps de POST /api/v1/settings/backups : aucun champ. */
  public record Sauvegarde() {}

  /** Corps de POST /api/v1/settings/backups/restore : le nom exact d'un fichier produit par une sauvegarde. */
  public record Restauration(
      @NotNull(message = "Nom de fichier de sauvegarde invalide")
      @Pattern(regexp = ParametresController.BACKUP_FILENAME, message = "Nom de fichier de sauvegarde invalide") String filename) {}
}
