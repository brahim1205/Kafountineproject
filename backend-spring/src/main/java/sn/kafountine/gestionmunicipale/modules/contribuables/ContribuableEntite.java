package sn.kafountine.gestionmunicipale.modules.contribuables;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * Entité JPA de la table "Contribuable" (schéma créé et migré par Prisma, voir database/prisma/schema.prisma).
 * Hibernate suit ses modifications : un champ changé dans une transaction est écrit au COMMIT (dirty checking).
 * Les dates sont des timestamp sans fuseau (DateTime de Prisma) : @JdbcTypeCode(TIMESTAMP) les écrit comme le fait
 * Spring JDBC dans les autres modules (Timestamp.from), au lieu du timestamp avec fuseau qu'Hibernate choisit pour un
 * Instant. Elle ne sort pas du dépôt : le service et les contrôleurs ne voient que le record {@link Contribuable}.
 */
@Entity
@Table(name = "Contribuable")
class ContribuableEntite {
  @Id
  private String id;
  private String nin;
  @Column(nullable = false)
  private String nom;
  @Column(nullable = false)
  private String prenom;
  @Column(nullable = false)
  @JdbcTypeCode(SqlTypes.TIMESTAMP)
  private Instant dateNaiss;
  @Column(nullable = false)
  private String lieuNaiss;
  @Column(nullable = false)
  private String adresse;
  @Column(nullable = false)
  private String telephone;
  private String email;
  private String profession;
  @Column(nullable = false)
  private String typeContribuable;
  private String zone;
  @Column(nullable = false, precision = 14, scale = 2)
  private BigDecimal montantImpot;
  @Column(nullable = false)
  private boolean isActive;
  @Column(nullable = false, updatable = false)
  @JdbcTypeCode(SqlTypes.TIMESTAMP)
  private Instant createdAt;
  @Column(nullable = false)
  @JdbcTypeCode(SqlTypes.TIMESTAMP)
  private Instant updatedAt;

  /** Pour Hibernate, qui crée l'objet avant de le remplir. */
  protected ContribuableEntite() {}

  ContribuableEntite(String id, Instant creeLe) {
    this.id = id;
    this.createdAt = enBase(creeLe);
    this.updatedAt = createdAt;
  }

  /**
   * Les colonnes de date gardent la milliseconde (timestamp(3) de Prisma). L'entité est arrondie de même : relue
   * dans la même transaction (cache d'Hibernate, sans requête), elle donne la valeur qu'aurait rendue la base.
   */
  private static Instant enBase(Instant instant) {
    return instant == null ? null : instant.truncatedTo(ChronoUnit.MILLIS);
  }

  /**
   * Change une colonne. Les noms sont ceux de la table, fixés par le service (même contrat que la version JDBC).
   * Une colonne inconnue est une erreur de programmation, pas une saisie : elle n'est jamais ignorée en silence.
   */
  void changer(String colonne, Object valeur) {
    switch (colonne) {
      case "nin" -> nin = (String) valeur;
      case "nom" -> nom = (String) valeur;
      case "prenom" -> prenom = (String) valeur;
      case "dateNaiss" -> dateNaiss = enBase((Instant) valeur);
      case "lieuNaiss" -> lieuNaiss = (String) valeur;
      case "adresse" -> adresse = (String) valeur;
      case "telephone" -> telephone = (String) valeur;
      case "email" -> email = (String) valeur;
      case "profession" -> profession = (String) valeur;
      case "typeContribuable" -> typeContribuable = (String) valeur;
      case "zone" -> zone = (String) valeur;
      case "montantImpot" -> montantImpot = BigDecimal.valueOf(((Number) valeur).doubleValue());
      case "isActive" -> isActive = (Boolean) valeur;
      case "id", "createdAt", "updatedAt" -> { /* fixés à la création ou par le dépôt */ }
      default -> throw new IllegalArgumentException("Colonne inconnue : " + colonne);
    }
  }

  void modifieLe(Instant instant) {
    updatedAt = enBase(instant);
  }

  Contribuable versFiche() {
    return new Contribuable(id, nin, nom, prenom, dateNaiss, lieuNaiss, adresse, telephone, email, profession, typeContribuable, zone,
        montantImpot.doubleValue(), isActive, createdAt, updatedAt);
  }
}
