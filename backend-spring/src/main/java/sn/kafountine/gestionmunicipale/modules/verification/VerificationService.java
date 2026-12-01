package sn.kafountine.gestionmunicipale.modules.verification;

import java.util.Map;
import org.springframework.stereotype.Service;
import sn.kafountine.gestionmunicipale.shared.config.JacksonConfig;
import sn.kafountine.gestionmunicipale.shared.errors.AppException;
import sn.kafountine.gestionmunicipale.shared.persistence.Db;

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
    Map<String, Object> row = recus.recu(numero.strip());
    if (row == null) throw AppException.notFound("Aucun reçu de la commune ne porte ce numéro.");
    return new VerificationVues.Recu(row.get("numero"), row.get("source"), Db.str(row, "objet").strip(), Db.num(row, "montant"),
        JacksonConfig.iso(Db.date(row, "d")), row.get("etat"));
  }
}
