package sn.kafountine.gestionmunicipale.modules.contribuables;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Interface Spring Data JPA : Spring en écrit l'implémentation au démarrage. Les requêtes simples se déduisent du
 * nom de la méthode (findByNin → WHERE nin = ?) ; la recherche multi-critères passe par des Specification.
 */
interface ContribuablesJpa extends JpaRepository<ContribuableEntite, String>, JpaSpecificationExecutor<ContribuableEntite> {

  Optional<ContribuableEntite> findByNin(String nin);

  /**
   * Requête native : la forme comparable du numéro (voir Sql.cleTelephone) est une expression PostgreSQL, que JPQL
   * ne sait pas écrire. C'est aussi l'expression de l'index unique, que PostgreSQL utilise donc ici.
   */
  @Query(nativeQuery = true, value = """
      SELECT * FROM "Contribuable"
      WHERE regexp_replace(regexp_replace(regexp_replace("telephone", '[^0-9]', '', 'g'), '^00', ''), '^221([0-9]{9})$', '\\1') = :cle
      LIMIT 1""")
  Optional<ContribuableEntite> findByCleTelephone(@Param("cle") String cle);

  @Query(nativeQuery = true, value = """
      SELECT (SELECT COUNT(*) FROM "Transaction" WHERE "contribuableId" = :id),
             (SELECT COUNT(*) FROM "EtatCivilRequest" WHERE "contribuableId" = :id),
             (SELECT COUNT(*) FROM "UrbanismeCase" WHERE "contribuableId" = :id),
             (SELECT COUNT(*) FROM "MotoRegistration" WHERE "proprietaireId" = :id)""")
  Object[] compterRattachements(@Param("id") String id);
}
