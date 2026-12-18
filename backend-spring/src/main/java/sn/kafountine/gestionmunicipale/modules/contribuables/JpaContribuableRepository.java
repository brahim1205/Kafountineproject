package sn.kafountine.gestionmunicipale.modules.contribuables;

import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Repository;
import sn.kafountine.gestionmunicipale.shared.persistence.Sql;
import sn.kafountine.gestionmunicipale.shared.text.Telephone;

/**
 * Dépôt des contribuables en JPA / Hibernate. Même contrat que {@link JdbcContribuableRepository} : le service ne
 * sait pas laquelle des deux il utilise. Choix par la propriété kafountine.persistance.contribuables (jpa par défaut,
 * jdbc pour revenir à Spring JDBC sans changer de code : variable KAFOUNTINE_PERSISTANCE_CONTRIBUABLES=jdbc).
 */
@Repository
@ConditionalOnProperty(name = "kafountine.persistance.contribuables", havingValue = "jpa", matchIfMissing = true)
class JpaContribuableRepository implements ContribuableRepository {
  private static final Sort RECENTS_DABORD = Sort.by(Sort.Direction.DESC, "createdAt");
  private final ContribuablesJpa jpa;

  JpaContribuableRepository(ContribuablesJpa jpa) {
    this.jpa = jpa;
    LoggerFactory.getLogger(ContribuableRepository.class).info("Contribuables : persistance JPA (Hibernate)");
  }

  @Override
  public Contribuable parId(String id) {
    return jpa.findById(id).map(ContribuableEntite::versFiche).orElse(null);
  }

  @Override
  public Contribuable parNin(String nin) {
    return jpa.findByNin(nin).map(ContribuableEntite::versFiche).orElse(null);
  }

  @Override
  public Contribuable parTelephone(String telephone) {
    return jpa.findByCleTelephone(Telephone.cle(telephone)).map(ContribuableEntite::versFiche).orElse(null);
  }

  /** Chaque mot saisi doit apparaître (sans tenir compte de la casse) dans le NIN, le nom, le prénom ou le téléphone. */
  static Specification<ContribuableEntite> recherche(String search, Boolean isActive) {
    return (Root<ContribuableEntite> fiche, jakarta.persistence.criteria.CriteriaQuery<?> requete, CriteriaBuilder cb) -> {
      List<Predicate> conditions = new ArrayList<>();
      if (isActive != null) conditions.add(cb.equal(fiche.get("isActive"), isActive));
      String[] mots = search == null ? new String[0] : search.trim().split("\\s+");
      for (String mot : mots) {
        if (mot.isEmpty()) continue;
        String motif = Sql.contient(mot).toLowerCase(Locale.ROOT);
        conditions.add(cb.or(
            cb.like(cb.lower(fiche.<String>get("nin")), motif, '\\'),
            cb.like(cb.lower(fiche.<String>get("nom")), motif, '\\'),
            cb.like(cb.lower(fiche.<String>get("prenom")), motif, '\\'),
            cb.like(cb.lower(fiche.<String>get("telephone")), motif, '\\')));
      }
      return cb.and(conditions.toArray(Predicate[]::new));
    };
  }

  @Override
  public List<Contribuable> page(String search, Boolean isActive, int limit, long offset) {
    // Le service demande toujours un décalage multiple de la taille de page (page - 1) × limit.
    PageRequest page = PageRequest.of((int) (offset / limit), limit, RECENTS_DABORD);
    return jpa.findAll(recherche(search, isActive), page).map(ContribuableEntite::versFiche).getContent();
  }

  @Override
  public long compter(String search, Boolean isActive) {
    return jpa.count(recherche(search, isActive));
  }

  @Override
  public void inserer(Map<String, Object> valeurs, Instant now) {
    ContribuableEntite fiche = new ContribuableEntite((String) valeurs.get("id"), now);
    fiche.changer("montantImpot", BigDecimal.ZERO);
    valeurs.forEach(fiche::changer);
    // saveAndFlush : l'INSERT part tout de suite, pas au COMMIT. Un doublon (index unique) lève donc l'erreur ici,
    // dans le try du service qui la traduit en 409, au lieu d'un 500 à la fin de la transaction.
    jpa.saveAndFlush(fiche);
  }

  @Override
  public void modifier(String id, Map<String, Object> colonnes, Instant updatedAt) {
    ContribuableEntite fiche = jpa.findById(id).orElse(null);
    if (fiche == null) return;
    colonnes.forEach(fiche::changer);
    fiche.modifieLe(updatedAt);
    // Pas d'appel à save : l'entité est suivie, Hibernate écrit l'UPDATE des seuls champs changés. flush pour la
    // même raison qu'à l'insertion.
    jpa.flush();
  }

  @Override
  public Rattachements rattachements(String id) {
    Object[] ligne = jpa.compterRattachements(id);
    // Selon la version d'Hibernate, une ligne unique peut arriver enveloppée dans un tableau d'un élément.
    if (ligne.length == 1 && ligne[0] instanceof Object[] interieur) ligne = interieur;
    return new Rattachements(((Number) ligne[0]).longValue(), ((Number) ligne[1]).longValue(), ((Number) ligne[2]).longValue(),
        ((Number) ligne[3]).longValue());
  }

  @Override
  public void supprimer(String id) {
    jpa.deleteById(id);
  }
}
