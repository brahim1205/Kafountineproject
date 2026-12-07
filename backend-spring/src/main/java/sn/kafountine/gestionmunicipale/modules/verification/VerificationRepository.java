package sn.kafountine.gestionmunicipale.modules.verification;

import java.time.Instant;

/** Recherche d'un reçu de la commune, tous modules confondus, par son numéro. */
public interface VerificationRepository {
  /** Reçu portant ce numéro (sans tenir compte de la casse) : numero, source, objet, montant, d, etat ; null si aucun. */
  record Recu(String numero, String source, String objet, double montant, Instant date, String etat) {}

  Recu recu(String numero);
}
