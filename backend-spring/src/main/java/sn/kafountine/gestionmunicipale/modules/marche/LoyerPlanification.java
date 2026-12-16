package sn.kafountine.gestionmunicipale.modules.marche;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Déclenche la génération des loyers au démarrage puis chaque nuit. Séparé de {@link LoyerService} pour que
 * l'appel passe par Spring, qui ouvre la transaction : le verrou tient et tout est annulé en cas d'échec.
 */
@Component
public class LoyerPlanification {
  private static final Logger LOG = LoggerFactory.getLogger(LoyerPlanification.class);
  private final LoyerService loyers;

  public LoyerPlanification(LoyerService loyers) {
    this.loyers = loyers;
  }

  @EventListener(ApplicationReadyEvent.class)
  public void auDemarrage() {
    executer();
  }

  @Scheduled(cron = "0 5 0 * * *", zone = "UTC")
  public void chaqueJour() {
    executer();
  }

  private void executer() {
    try {
      int crees = loyers.genererInterne(null);
      if (crees > 0) LOG.info("{} loyer(s) dû(s) créé(s)", crees);
    } catch (RuntimeException failure) {
      // Une échéance manquée est reprise au prochain passage : l'application reste disponible.
      LOG.error("Génération des loyers impossible", failure);
    }
  }
}
