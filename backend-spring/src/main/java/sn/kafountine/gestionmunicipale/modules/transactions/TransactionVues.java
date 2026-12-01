package sn.kafountine.gestionmunicipale.modules.transactions;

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
  public record Ticket(Object id, Object numero, Object contribuableId, Object agentId, Object categorie, Object service, Object quantite,
      Object tarifUnitaire, Object montant, Object modePaiement, Object statut, Object date, Object year, Object createdAt, Object updatedAt) {}

  /** Contribuable d'un ticket : sa fiche complète, l'impôt annuel en Decimal. */
  public record Contribuable(Object id, Object nin, Object nom, Object prenom, Object dateNaiss, Object lieuNaiss, Object adresse, Object telephone,
      Object email, Object profession, Object typeContribuable, Object zone, Object montantImpot, Object isActive, Object createdAt, Object updatedAt) {}

  /** Agent d'un ticket : son compte, jamais son mot de passe. */
  public record Agent(Object id, Object email, Object nom, Object prenom, Object role, Object telephone, Object isActive, Object lastLogin,
      Object createdAt, Object updatedAt) {}

  /** Ticket de la liste, avec son contribuable et son agent. */
  public record TicketDetaille(Object id, Object numero, Object contribuableId, Object agentId, Object categorie, Object service, Object quantite,
      Object tarifUnitaire, Object montant, Object modePaiement, Object statut, Object date, Object year, Object createdAt, Object updatedAt,
      Contribuable contribuable, Agent agent) {}

  public record PageTickets(List<TicketDetaille> data, Map<String, Object> meta) {}

  public record CategorieUtilisee(Object valeur, String libelle, long nombre) {}

  public record PartCategorie(String nom, double montant, long pourcentage) {}

  /** Recettes payées d'une période, par catégorie. */
  public record Periode(double total, long transactions, List<PartCategorie> categories) {}

  public record Statistiques(Periode aujourdhui, Periode mois, Periode annee, long totalTransactions, double recettesPayees, double recettesTotal) {}

  /** Ligne d'un ticket après écriture : montants en Decimal (chaîne), comme Prisma les rend. */
  public static Ticket ticketEcrit(Map<String, Object> r) {
    return new Ticket(r.get("id"), r.get("numero"), r.get("contribuableId"), r.get("agentId"), r.get("categorie"), r.get("service"), r.get("quantite"),
        Js.decimal(r.get("tarifUnitaire")), Js.decimal(r.get("montant")), r.get("modePaiement"), r.get("statut"), r.get("date"), r.get("year"),
        r.get("createdAt"), r.get("updatedAt"));
  }

  public static TicketDetaille ticket(Map<String, Object> r, Map<String, Object> contribuable, Map<String, Object> agent) {
    return new TicketDetaille(r.get("id"), r.get("numero"), r.get("contribuableId"), r.get("agentId"), r.get("categorie"), r.get("service"),
        r.get("quantite"), r.get("tarifUnitaire"), r.get("montant"), r.get("modePaiement"), r.get("statut"), r.get("date"), r.get("year"),
        r.get("createdAt"), r.get("updatedAt"), contribuable(contribuable), agent(agent));
  }

  private static Contribuable contribuable(Map<String, Object> c) {
    if (c == null) return null;
    return new Contribuable(c.get("id"), c.get("nin"), c.get("nom"), c.get("prenom"), c.get("dateNaiss"), c.get("lieuNaiss"), c.get("adresse"),
        c.get("telephone"), c.get("email"), c.get("profession"), c.get("typeContribuable"), c.get("zone"), Js.decimal(c.get("montantImpot")),
        c.get("isActive"), c.get("createdAt"), c.get("updatedAt"));
  }

  private static Agent agent(Map<String, Object> a) {
    if (a == null) return null;
    return new Agent(a.get("id"), a.get("email"), a.get("nom"), a.get("prenom"), a.get("role"), a.get("telephone"), a.get("isActive"),
        a.get("lastLogin"), a.get("createdAt"), a.get("updatedAt"));
  }
}
