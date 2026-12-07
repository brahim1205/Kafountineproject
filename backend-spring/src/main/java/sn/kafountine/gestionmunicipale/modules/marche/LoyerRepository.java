package sn.kafountine.gestionmunicipale.modules.marche;

import java.util.List;

/** Accès SQL à la génération des loyers dus du marché. */
public interface LoyerRepository {
  /** Verrou de transaction : une seule génération à la fois, même sur plusieurs instances. */
  void verrouiller(long verrou);

  /** Place occupée à louer : son tarif par période (mois, trimestre…). */
  record PlaceALouer(String id, String periode, double tarif) {}

  /** Places occupées à tarif positif de l'année (une seule si placeId est donné). */
  List<PlaceALouer> placesALouer(int year, String placeId);

  /**
   * Crée le loyer en attente de la période, sauf s'il existe déjà un paiement non annulé portant ce
   * libellé ou le mois seul. Renvoie 1 si un loyer a été créé, 0 sinon.
   */
  int creerLoyerSiAbsent(String placeId, double montant, String libelle, String moisSeul, int year);

  /** Copie sur l'année les places de l'année précédente qui n'y existent pas encore ; renvoie leur nombre. */
  int reconduirePlaces(int year);
}
