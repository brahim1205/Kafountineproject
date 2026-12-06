package sn.kafountine.gestionmunicipale.shared.domain;

import sn.kafountine.gestionmunicipale.shared.text.Texte;

/** Fiche résumée d'un contribuable, partagée par les modules (PrismaContribuableLookup côté Node). */
public interface ContribuableLookup {
  /** Identité et coordonnées d'un contribuable ; le NIN est facultatif. */
  record Resume(String id, String nom, String prenom, String nin, String telephone, String adresse) {
    /** Prénom et nom, ou null s'ils sont tous deux vides. */
    public String nomComplet() {
      String nomComplet = Texte.nomComplet(prenom, nom);
      return nomComplet.isEmpty() ? null : nomComplet;
    }
  }

  Resume findById(String id);
}
