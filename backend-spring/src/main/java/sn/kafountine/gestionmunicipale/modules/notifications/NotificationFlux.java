package sn.kafountine.gestionmunicipale.modules.notifications;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArraySet;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * Flux des notifications en temps réel (Server-Sent Events) : chaque onglet connecté garde une connexion ouverte,
 * et le serveur y signale qu'une notification vient d'arriver. Le navigateur recharge alors la cloche. Le flux ne
 * transporte aucune donnée : la notification elle-même se lit par GET /notifications, avec les droits habituels.
 */
@Component
public class NotificationFlux {
  /** Une connexion est rouverte par le navigateur après ce délai : le jeton d'accès est alors revérifié. */
  static final long DUREE_MS = 15 * 60_000L;
  /** Plafond de connexions par compte (onglets ouverts) : la plus ancienne est fermée au-delà. */
  static final int CONNEXIONS_PAR_COMPTE = 5;

  private final Map<String, Set<SseEmitter>> abonnes = new ConcurrentHashMap<>();

  public SseEmitter abonner(String userId) {
    SseEmitter emetteur = new SseEmitter(DUREE_MS);
    Set<SseEmitter> connexions = abonnes.computeIfAbsent(userId, cle -> new CopyOnWriteArraySet<>());
    while (connexions.size() >= CONNEXIONS_PAR_COMPTE) {
      SseEmitter ancienne = connexions.iterator().next();
      connexions.remove(ancienne);
      ancienne.complete();
    }
    connexions.add(emetteur);
    emetteur.onCompletion(() -> retirer(userId, emetteur));
    emetteur.onTimeout(emetteur::complete);
    emetteur.onError(erreur -> retirer(userId, emetteur));
    envoyer(userId, emetteur, SseEmitter.event().name("connecte").data("ok"));
    return emetteur;
  }

  /** Signale une nouvelle notification à ces comptes, une fois la transaction en cours validée. */
  public void signaler(Collection<String> userIds) {
    List<String> cibles = List.copyOf(userIds);
    if (cibles.isEmpty()) return;
    if (TransactionSynchronizationManager.isSynchronizationActive()) {
      TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
        @Override
        public void afterCommit() {
          diffuser(cibles);
        }
      });
    } else {
      diffuser(cibles);
    }
  }

  private void diffuser(List<String> userIds) {
    for (String userId : userIds) {
      for (SseEmitter emetteur : abonnes.getOrDefault(userId, Set.of())) {
        envoyer(userId, emetteur, SseEmitter.event().name("notification").data("nouvelle"));
      }
    }
  }

  /** Battement régulier : garde la connexion ouverte à travers les proxys et repère les onglets fermés. */
  @Scheduled(fixedRate = 25_000)
  void battement() {
    for (Map.Entry<String, Set<SseEmitter>> entree : abonnes.entrySet()) {
      for (SseEmitter emetteur : new ArrayList<>(entree.getValue())) {
        envoyer(entree.getKey(), emetteur, SseEmitter.event().comment("battement"));
      }
    }
  }

  int connexions(String userId) {
    return abonnes.getOrDefault(userId, Set.of()).size();
  }

  private void envoyer(String userId, SseEmitter emetteur, SseEmitter.SseEventBuilder evenement) {
    try {
      emetteur.send(evenement);
    } catch (IOException | IllegalStateException fermee) {
      retirer(userId, emetteur);
    }
  }

  private void retirer(String userId, SseEmitter emetteur) {
    abonnes.computeIfPresent(userId, (cle, connexions) -> {
      connexions.remove(emetteur);
      return connexions.isEmpty() ? null : connexions;
    });
  }
}
