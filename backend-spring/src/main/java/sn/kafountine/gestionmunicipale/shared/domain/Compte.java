package sn.kafountine.gestionmunicipale.shared.domain;

import sn.kafountine.gestionmunicipale.shared.text.Texte;
import com.fasterxml.jackson.annotation.JsonIgnore;
import java.time.Instant;
import java.util.Map;
import sn.kafountine.gestionmunicipale.shared.persistence.Db;

/**
 * Compte d'un utilisateur lu en base ("User"). Le hachage du mot de passe n'est jamais sérialisé :
 * les réponses de l'API passent par leurs propres DTO.
 */
public record Compte(String id, String email, @JsonIgnore String motDePasse, String nom, String prenom, String role, String telephone,
    boolean isActive, Instant lastLogin, Instant createdAt, Instant updatedAt) {

  /** Compte lu dans une ligne de "User" ; null si la ligne est absente. */
  public static Compte depuis(Map<String, Object> row) {
    if (row == null) return null;
    return new Compte(Db.str(row, "id"), Db.str(row, "email"), Db.str(row, "password"), Db.str(row, "nom"), Db.str(row, "prenom"), Db.str(row, "role"),
        Db.str(row, "telephone"), Boolean.TRUE.equals(row.get("isActive")), Db.date(row, "lastLogin"), Db.date(row, "createdAt"),
        Db.date(row, "updatedAt"));
  }

  /** Prénom et nom, séparés d'une espace. */
  public String nomAffiche() {
    return Texte.nomComplet(prenom, nom);
  }
}
