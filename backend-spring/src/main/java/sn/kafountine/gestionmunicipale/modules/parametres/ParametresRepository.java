package sn.kafountine.gestionmunicipale.modules.parametres;

import java.util.List;
import java.util.Map;
import sn.kafountine.gestionmunicipale.shared.persistence.Db;

/** Accès SQL aux paramètres : tarifs officiels, pénalités et anciennes tables de paramètres. */
public interface ParametresRepository {
  /** Tarif officiel tel que lu en base, avec le nom et la description de sa catégorie. */
  record TarifOfficiel(String id, String categoryId, String categorie, String nom, double montant, String unite, String description,
      Boolean actif) {
    static TarifOfficiel depuis(Map<String, Object> r) {
      if (r == null) return null;
      return new TarifOfficiel(Db.str(r, "id"), Db.str(r, "categoryId"), Db.str(r, "categorie"), Db.str(r, "nom"), Db.num(r, "montant"),
          Db.str(r, "unite"), Db.str(r, "description"), r.get("actif") instanceof Boolean b ? b : null);
    }
  }

  /** Pénalité du barème. */
  record PenaliteBareme(String id, String type, String description, double montant, String delai, Boolean actif) {
    static PenaliteBareme depuis(Map<String, Object> r) {
      if (r == null) return null;
      return new PenaliteBareme(Db.str(r, "id"), Db.str(r, "type"), Db.str(r, "description"), Db.num(r, "montant"), Db.str(r, "delai"),
          r.get("actif") instanceof Boolean b ? b : null);
    }
  }

  record Tarif(String categoryId, String nom, double montant, String unite, boolean actif) {}

  record Penalite(String type, String description, double montant, String delai, boolean actif) {}

  // --- Tarifs ------------------------------------------------------------------------------------

  List<TarifOfficiel> tarifs();

  TarifOfficiel tarif(String id);

  /** Id de la catégorie de ce nom (sans tenir compte de la casse), null si elle n'existe pas. */
  String idCategorieParNom(String nom);

  boolean categorieExiste(String id);

  /** Nouvelle catégorie active, placée après les autres. */
  void insererCategorie(String id, String nom);

  void changerDescriptionCategorie(String id, Object description);

  /** Nouveau tarif, placé après les autres tarifs de sa catégorie. */
  void insererTarif(String id, Tarif t);

  void modifierTarif(String id, Tarif t);

  void supprimerTarif(String id);

  // --- Pénalités ---------------------------------------------------------------------------------

  List<PenaliteBareme> penalites();

  PenaliteBareme penalite(String id);

  PenaliteBareme insererPenalite(String id, Penalite p);

  PenaliteBareme modifierPenalite(String id, Penalite p);

  void supprimerPenalite(String id);

  // --- Valeurs par défaut des anciennes tables ---------------------------------------------------

  boolean anciensTarifsVides();

  boolean penalitesVides();

  boolean permissionsVides();

  void insererPermission(String module, String role, boolean enabled);

  /** Anciens tarifs par défaut : catégorie, nom, montant, unité, description. Actifs. */
  void insererAnciensTarifs(String[][] lignes);

  /** Pénalités par défaut : type, description, montant, délai. Actives. */
  void insererPenalitesParDefaut(String[][] lignes);
}
