package sn.kafountine.gestionmunicipale.modules.motos;

import java.time.Instant;
import java.util.Map;
import sn.kafountine.gestionmunicipale.shared.domain.ContribuableLookup;
import sn.kafountine.gestionmunicipale.shared.persistence.Db;

/**
 * Fiche d'une moto lue en base, avec les noms de ses titulaires quand la requête les joint.
 * L'échéance (`prochainPaiement`) et le drapeau de retard font la dette (voir {@link MotoReglement}).
 */
public record MotoFiche(String id, String matricule, String marque, String modele, Integer annee, String couleur, String proprietaireId,
    String conducteurId, String permis, String statut, String photo, boolean enRetard, Double montantPenalite, Instant prochainPaiement,
    Instant dernierPaiement, Integer year, Titulaires titulaires) {

  /** Noms des titulaires ; le conducteur vaut le propriétaire quand il n'est pas renseigné. */
  public record Titulaires(String proprietaireNom, String proprietairePrenom, String proprietaireNin, String proprietaireTelephone,
      String conducteurNom, String conducteurPrenom, String conducteurNin, String conducteurTelephone) {

    public static final Titulaires AUCUN = new Titulaires(null, null, null, null, null, null, null, null);

    static Titulaires depuis(Map<String, Object> row) {
      return new Titulaires(Db.str(row, "proprietaireNom"), Db.str(row, "proprietairePrenom"), Db.str(row, "proprietaireNin"),
          Db.str(row, "proprietaireTelephone"), Db.str(row, "conducteurNom"), Db.str(row, "conducteurPrenom"), Db.str(row, "conducteurNin"),
          Db.str(row, "conducteurTelephone"));
    }

    /** peopleDisplay : chaque champ du conducteur vide reprend celui du propriétaire. */
    public static Titulaires de(ContribuableLookup.Resume proprietaire, ContribuableLookup.Resume conducteur) {
      return new Titulaires(proprietaire.nom(), proprietaire.prenom(), proprietaire.nin(), proprietaire.telephone(),
          ou(conducteur == null ? null : conducteur.nom(), proprietaire.nom()), ou(conducteur == null ? null : conducteur.prenom(), proprietaire.prenom()),
          ou(conducteur == null ? null : conducteur.nin(), proprietaire.nin()), ou(conducteur == null ? null : conducteur.telephone(), proprietaire.telephone()));
    }

    private static String ou(String conducteur, String proprietaire) {
      return conducteur != null && !conducteur.isEmpty() ? conducteur : proprietaire;
    }
  }

  /** Fiche lue dans une ligne de "MotoRegistration" (et ses jointures) ; null si la ligne est absente. */
  public static MotoFiche depuis(Map<String, Object> row) {
    if (row == null) return null;
    return new MotoFiche(Db.str(row, "id"), Db.str(row, "matricule"), Db.str(row, "marque"), Db.str(row, "modele"), entier(row.get("annee")),
        Db.str(row, "couleur"), Db.str(row, "proprietaireId"), Db.str(row, "conducteurId"), Db.str(row, "permis"), Db.str(row, "statut"),
        Db.str(row, "photo"), Boolean.TRUE.equals(row.get("enRetard")), row.get("montantPenalite") == null ? null : Db.num(row, "montantPenalite"),
        Db.date(row, "prochainPaiement"), Db.date(row, "dernierPaiement"),
        entier(row.get("year")), Titulaires.depuis(row));
  }

  static Integer entier(Object value) {
    return value instanceof Number n ? n.intValue() : null;
  }

  public MotoFiche avecTitulaires(Titulaires t) {
    return new MotoFiche(id, matricule, marque, modele, annee, couleur, proprietaireId, conducteurId, permis, statut, photo, enRetard,
        montantPenalite, prochainPaiement, dernierPaiement, year, t);
  }

  /** La moto telle qu'elle est juste après un paiement : une cotisation la remet à jour jusqu'à `prochaine`. */
  public MotoFiche apresPaiement(boolean cotisation, Instant datePaiement, Instant prochaine) {
    return new MotoFiche(id, matricule, marque, modele, annee, couleur, proprietaireId, conducteurId, permis, statut, photo,
        !cotisation && enRetard, montantPenalite, prochaine, cotisation ? datePaiement : dernierPaiement, year, titulaires);
  }
}
