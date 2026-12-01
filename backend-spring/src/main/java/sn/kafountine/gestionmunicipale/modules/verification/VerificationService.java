package sn.kafountine.gestionmunicipale.modules.verification;

import org.springframework.stereotype.Service;
import sn.kafountine.gestionmunicipale.shared.config.JacksonConfig;
import sn.kafountine.gestionmunicipale.shared.errors.AppException;

/**
 * Vérification publique d'un reçu (interface contribuable du cahier des charges) : n'importe qui peut
 * contrôler qu'un numéro de reçu existe, son objet, son montant et s'il est toujours valide.
 * Aucune donnée personnelle n'est renvoyée (ni nom, ni NIN, ni téléphone, ni agent).
 */
@Service
public class VerificationService {
  private final VerificationRepository recus;

  public VerificationService(VerificationRepository recus) {
    this.recus = recus;
  }

  public VerificationVues.Recu verifier(String numero) {
    VerificationRepository.Recu row = recus.recu(numero.strip());
    if (row == null) throw AppException.notFound("Aucun reçu de la commune ne porte ce numéro.");
    return new VerificationVues.Recu(row.numero(), row.source(), row.objet().strip(), row.montant(), JacksonConfig.iso(row.date()), row.etat());
  }
}
