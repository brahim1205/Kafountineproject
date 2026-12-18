package sn.kafountine.gestionmunicipale.modules.contribuables;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import sn.kafountine.gestionmunicipale.shared.persistence.Db;

/** Un seul dépôt de contribuables est créé : JPA par défaut, Spring JDBC si kafountine.persistance.contribuables=jdbc. */
class ChoixPersistanceTest {
  private final ApplicationContextRunner contexte = new ApplicationContextRunner()
      .withBean(Db.class, () -> mock(Db.class))
      .withBean(ContribuablesJpa.class, () -> mock(ContribuablesJpa.class))
      .withUserConfiguration(JdbcContribuableRepository.class, JpaContribuableRepository.class);

  @Test
  void jpaParDefaut() {
    contexte.run(c -> assertThat(c).hasSingleBean(ContribuableRepository.class).hasSingleBean(JpaContribuableRepository.class));
  }

  @Test
  void jdbcSurDemande() {
    contexte.withPropertyValues("kafountine.persistance.contribuables=jdbc")
        .run(c -> assertThat(c).hasSingleBean(ContribuableRepository.class).hasSingleBean(JdbcContribuableRepository.class));
  }

  @Test
  void uneValeurInconnueNeCreeAucunDepot() {
    // Une faute de frappe fait échouer le démarrage (service sans dépôt) au lieu de choisir en silence.
    contexte.withPropertyValues("kafountine.persistance.contribuables=hibernate")
        .run(c -> assertThat(c).doesNotHaveBean(ContribuableRepository.class));
  }
}
