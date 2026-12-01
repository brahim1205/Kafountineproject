package sn.kafountine.gestionmunicipale.modules.contribuables;

/**
 * Champs envoyés pour créer ou modifier une fiche, déjà validés par le contrôleur. Un champ null
 * est absent : à la modification, il garde sa valeur ; un NIN vide efface le NIN.
 */
public record ContribuableInput(String nin, String nom, String prenom, String dateNaiss, String lieuNaiss, String adresse, String telephone,
    String email, String profession, String typeContribuable, String zone, Double montantImpot, Boolean isActive) {}
