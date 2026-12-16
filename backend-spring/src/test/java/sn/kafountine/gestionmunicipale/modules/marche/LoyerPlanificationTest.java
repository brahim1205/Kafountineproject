package sn.kafountine.gestionmunicipale.modules.marche;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.transaction.support.SimpleTransactionStatus;

/** La génération planifiée des loyers s'exécute dans une transaction, avec le vrai mécanisme de Spring. */
class LoyerPlanificationTest {
  @Configuration
  @EnableTransactionManagement
  static class Transactions {}

  private final LoyerRepository loyers = mock(LoyerRepository.class);
  private final PlatformTransactionManager transactions = mock(PlatformTransactionManager.class);

  private void planifier() {
    when(transactions.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
    try (var spring = new AnnotationConfigApplicationContext()) {
      spring.registerBean(LoyerRepository.class, () -> loyers);
      spring.registerBean(PlatformTransactionManager.class, () -> transactions);
      spring.register(Transactions.class, LoyerService.class, LoyerPlanification.class);
      spring.refresh();
      spring.getBean(LoyerPlanification.class).chaqueJour();
    }
  }

  @Test
  void leVerrouEstPrisDansLaTransaction() {
    planifier();
    InOrder ordre = inOrder(transactions, loyers);
    ordre.verify(transactions).getTransaction(any());
    ordre.verify(loyers).verrouiller(anyLong());
    ordre.verify(loyers).placesALouer(anyInt(), any());
    ordre.verify(transactions).commit(any());
  }

  @Test
  void unEchecAnnuleToutSansArreterLApplication() {
    doThrow(new IllegalStateException("base indisponible")).when(loyers).placesALouer(anyInt(), any());
    assertDoesNotThrow(this::planifier);
    verify(transactions).rollback(any());
    verify(transactions, never()).commit(any());
  }
}
