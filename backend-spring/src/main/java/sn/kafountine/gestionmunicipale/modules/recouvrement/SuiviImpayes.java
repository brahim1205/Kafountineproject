package sn.kafountine.gestionmunicipale.modules.recouvrement;

/** Lecture des impayés pour les autres modules (tableau de bord). Implémentation : {@link RecouvrementService}. */
public interface SuiviImpayes {
  RecouvrementVues.Impayes impayes(int limit);
}
