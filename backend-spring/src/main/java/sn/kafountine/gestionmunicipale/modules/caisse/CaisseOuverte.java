package sn.kafountine.gestionmunicipale.modules.caisse;

import java.time.Instant;

/**
 * Règle que les modules de recettes demandent à la caisse : on n'enregistre ni ne modifie une recette
 * sur une journée dont la caisse de l'agent est clôturée. Implémentée par {@link CaisseService}.
 */
public interface CaisseOuverte {
  /** Lève un conflit si la caisse de l'agent est clôturée le jour de {@code quand} (aujourd'hui si null). */
  void assertOuverte(String agentId, Instant quand);
}
