package sn.kafountine.gestionmunicipale.modules.rapports;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * Lecture des opérations d'une année et de leurs relations pour le journal des recettes et dépenses.
 * Chaque source est lue de la plus ancienne à la plus récente (date de création).
 */
public interface RapportRepository {
  /** Ticket : sa date d'opération si elle existe, sinon sa date de création. */
  record Ticket(String id, Instant date, String contribuableId, String categorie, String service, double montant) {}

  /** Demande d'état civil ou dossier d'urbanisme : `libelle` est le type de document ou de dossier. */
  record Demande(String id, Instant date, String contribuableId, String libelle, double montant) {}

  /** Paiement du marché ou des motos : `lien` désigne la place ou la moto ; date de paiement, sinon de création. */
  record Paiement(String id, Instant date, String lien, double montant) {}

  record Place(String numeroPlace, String occupantId) {}

  record Moto(String matricule, String proprietaireId) {}

  record Personne(String prenom, String nom) {}

  record DemandeBudget(String id, Instant date, String service, double montant, String motif, String description) {}

  record Formation(String id, Instant date, String responsable, double budget, String domaine) {}

  record Jeune(String id, Instant date, Personne personne) {}

  List<Ticket> tickets(int year);

  List<Demande> demandesEtatCivil(int year);

  List<Demande> dossiersUrbanisme(int year);

  List<Paiement> paiementsMarche(int year);

  List<Paiement> paiementsMotos(int year);

  List<DemandeBudget> demandesBudget(int year);

  List<Formation> formations(int year);

  List<Jeune> jeunes(int year);

  /** Prénom et nom des contribuables, par id. */
  Map<String, Personne> contribuables(Collection<String> ids);

  Map<String, Place> places(Collection<String> ids);

  Map<String, Moto> motos(Collection<String> ids);
}
