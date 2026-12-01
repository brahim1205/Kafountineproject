package sn.kafountine.gestionmunicipale.modules.quaipeche;

import java.util.Map;

/**
 * Entrées typées du quai de pêche, une par collection, construites à partir des champs validés par le
 * contrôleur. Un champ null est un champ absent : à la création il prend sa valeur par défaut, en mise à
 * jour il garde sa valeur actuelle.
 */
public final class QuaiPecheEntrees {
  private QuaiPecheEntrees() {}

  public record Pecheur(String nom, String prenom, String telephone, String nin, String adresse, String statut, Integer year) {}

  public record Embarcation(String nom, String immatriculation, String type, Double taille, String moteur, String statut, String pecheurId,
      Integer year) {}

  public record Commission(String pecheurId, Double poids, String typePoisson, Double temperatura, String observations, String statut,
      Integer year) {}

  public record Camion(String immatriculation, String marque, String modele, Double capacite, String chauffeur, String telephone, String statut,
      Integer year) {}

  public record Expedition(String camionId, Double poids, String destination, Double montant, String statut, String observations, Integer year) {}

  private static String texte(Map<String, Object> v, String key) {
    return v.get(key) instanceof String s ? s : null;
  }

  private static Double nombre(Map<String, Object> v, String key) {
    return v.get(key) instanceof Number n ? n.doubleValue() : null;
  }

  private static Integer entier(Map<String, Object> v, String key) {
    return v.get(key) instanceof Number n ? n.intValue() : null;
  }

  static Pecheur pecheur(Map<String, Object> v) {
    return new Pecheur(texte(v, "nom"), texte(v, "prenom"), texte(v, "telephone"), texte(v, "nin"), texte(v, "adresse"), texte(v, "statut"),
        entier(v, "year"));
  }

  static Embarcation embarcation(Map<String, Object> v) {
    return new Embarcation(texte(v, "nom"), texte(v, "immatriculation"), texte(v, "type"), nombre(v, "taille"), texte(v, "moteur"),
        texte(v, "statut"), texte(v, "pecheurId"), entier(v, "year"));
  }

  static Commission commission(Map<String, Object> v) {
    return new Commission(texte(v, "pecheurId"), nombre(v, "poids"), texte(v, "typePoisson"), nombre(v, "temperatura"), texte(v, "observations"),
        texte(v, "statut"), entier(v, "year"));
  }

  static Camion camion(Map<String, Object> v) {
    return new Camion(texte(v, "immatriculation"), texte(v, "marque"), texte(v, "modele"), nombre(v, "capacite"), texte(v, "chauffeur"),
        texte(v, "telephone"), texte(v, "statut"), entier(v, "year"));
  }

  static Expedition expedition(Map<String, Object> v) {
    return new Expedition(texte(v, "camionId"), nombre(v, "poids"), texte(v, "destination"), nombre(v, "montant"), texte(v, "statut"),
        texte(v, "observations"), entier(v, "year"));
  }
}
