package sn.kafountine.gestionmunicipale.modules.transactions;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import sn.kafountine.gestionmunicipale.shared.text.Js;

/**
 * Réponses de l'API des tickets : DTO typés. Les colonnes sont reprises telles que la base les rend
 * (les montants d'un ticket qui vient d'être écrit sont des chaînes, comme les Decimal de Prisma).
 */
public final class TransactionVues {
  private TransactionVues() {}

  /** Ligne d'un ticket, telle que stockée. */
  public record Ticket(String id, String numero, String contribuableId, String agentId, String categorie, String service, int quantite,
      String tarifUnitaire, String montant, String modePaiement, String statut, Instant date, Integer year, Instant createdAt, Instant updatedAt) {}

  /** Contribuable d'un ticket : sa fiche complète, l'impôt annuel en Decimal. */
  public record Contribuable(String id, String nin, String nom, String prenom, Instant dateNaiss, String lieuNaiss, String adresse, String telephone,
      String email, String profession, String typeContribuable, String zone, String montantImpot, boolean isActive, Instant createdAt, Instant updatedAt) {}

  /** Agent d'un ticket : son compte, jamais son mot de passe. */
  public record Agent(String id, String email, String nom, String prenom, String role, String telephone, boolean isActive, Instant lastLogin,
      Instant createdAt, Instant updatedAt) {}

  /** Ticket de la liste, avec son contribuable et son agent. */
  public record TicketDetaille(String id, String numero, String contribuableId, String agentId, String categorie, String service, int quantite,
      double tarifUnitaire, double montant, String modePaiement, String statut, Instant date, Integer year, Instant createdAt, Instant updatedAt,
      Contribuable contribuable, Agent agent) {}

  public record PageTickets(List<TicketDetaille> data, Map<String, Object> meta) {}

  public record CategorieUtilisee(String valeur, String libelle, long nombre) {}

  public record PartCategorie(String nom, double montant, long pourcentage) {}

  /** Recettes payées d'une période, par catégorie. */
  public record Periode(double total, long transactions, List<PartCategorie> categories) {}

  public record Statistiques(Periode aujourdhui, Periode mois, Periode annee, long totalTransactions, double recettesPayees, double recettesTotal) {}

  /** Ticket qui vient d'être écrit : montants en Decimal (chaîne), comme Prisma les rend. */
  public static Ticket ticketEcrit(sn.kafountine.gestionmunicipale.modules.transactions.Ticket t) {
    return new Ticket(t.id(), t.numero(), t.contribuableId(), t.agentId(), t.categorie(), t.service(), t.quantite(), Js.decimal(t.tarifUnitaire()),
        Js.decimal(t.montant()), t.modePaiement(), t.statut(), t.date(), t.year(), t.createdAt(), t.updatedAt());
  }

  public static TicketDetaille ticket(sn.kafountine.gestionmunicipale.modules.transactions.Ticket t,
      sn.kafountine.gestionmunicipale.modules.contribuables.Contribuable contribuable, TransactionRepository.Agent agent) {
    return new TicketDetaille(t.id(), t.numero(), t.contribuableId(), t.agentId(), t.categorie(), t.service(), t.quantite(), t.tarifUnitaire(),
        t.montant(), t.modePaiement(), t.statut(), t.date(), t.year(), t.createdAt(), t.updatedAt(), contribuable(contribuable), agent(agent));
  }

  private static Contribuable contribuable(sn.kafountine.gestionmunicipale.modules.contribuables.Contribuable c) {
    if (c == null) return null;
    return new Contribuable(c.id(), c.nin(), c.nom(), c.prenom(), c.dateNaiss(), c.lieuNaiss(), c.adresse(), c.telephone(), c.email(), c.profession(),
        c.typeContribuable(), c.zone(), Js.decimal(c.montantImpot()), c.isActive(), c.createdAt(), c.updatedAt());
  }

  private static Agent agent(TransactionRepository.Agent a) {
    if (a == null) return null;
    return new Agent(a.id(), a.email(), a.nom(), a.prenom(), a.role(), a.telephone(), a.isActive(), a.lastLogin(), a.createdAt(), a.updatedAt());
  }
}
