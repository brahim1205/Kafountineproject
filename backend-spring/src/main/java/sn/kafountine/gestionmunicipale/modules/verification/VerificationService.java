package sn.kafountine.gestionmunicipale.modules.verification;

import java.util.Map;
import org.springframework.stereotype.Service;
import sn.kafountine.gestionmunicipale.shared.config.JacksonConfig;
import sn.kafountine.gestionmunicipale.shared.errors.AppException;
import sn.kafountine.gestionmunicipale.shared.http.Api;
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

  public Map<String, Object> verifier(String numero) {
    Map<String, Object> row = recus.recu(numero.strip());
    if (row == null) throw AppException.notFound("Aucun reçu de la commune ne porte ce numéro.");
    return Api.map("numero", row.get("numero"), "service", row.get("source"), "objet", Db.str(row, "objet").strip(),
        "montant", Db.num(row, "montant"), "date", JacksonConfig.iso(Db.date(row, "d")), "etat", row.get("etat"));
  }
}
