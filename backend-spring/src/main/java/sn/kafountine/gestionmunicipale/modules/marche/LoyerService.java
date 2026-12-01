package sn.kafountine.gestionmunicipale.modules.marche;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.kafountine.gestionmunicipale.shared.persistence.Db;

/** Crée le loyer dû de chaque place occupée, une fois par période et sans rattrapage du passé. */
@Service
public class LoyerService {
  private static final Logger LOG = LoggerFactory.getLogger(LoyerService.class);
  private static final long VERROU = 727_001L;
  private static final String[] MOIS = {"Janvier", "Février", "Mars", "Avril", "Mai", "Juin", "Juillet", "Août", "Septembre", "Octobre", "Novembre", "Décembre"};
  private static final Set<String> TRIMESTRE = Set.of("trimestre", "trimestriel");
  private static final Set<String> SEMESTRE = Set.of("semestre", "semestriel");
  private static final Set<String> ANNEE = Set.of("annee", "année", "annuel");

  private final LoyerRepository loyers;

  public LoyerService(LoyerRepository loyers) {
    this.loyers = loyers;
  }

  /** Libellé de la période en cours pour un rythme de paiement ; les anciennes valeurs valent « mois ». */
  static String libelle(String rythme, LocalDate date) {
    String valeur = rythme == null ? "" : rythme.strip().toLowerCase(Locale.ROOT);
    int annee = date.getYear();
    int mois = date.getMonthValue();
    if (TRIMESTRE.contains(valeur)) {
      int trimestre = (mois - 1) / 3 + 1;
      return (trimestre == 1 ? "1er" : trimestre + "e") + " trimestre " + annee;
    }
    if (SEMESTRE.contains(valeur)) return (mois <= 6 ? "1er" : "2e") + " semestre " + annee;
    if (ANNEE.contains(valeur)) return "Année " + annee;
    return MOIS[mois - 1] + " " + annee;
  }

  /** Une saisie ancienne porte parfois le mois seul (« Février ») : c'est la même échéance. */
  static String moisSeul(String libelle) {
    int espace = libelle.indexOf(' ');
    return espace > 0 && List.of(MOIS).contains(libelle.substring(0, espace)) ? libelle.substring(0, espace) : libelle;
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
      int crees = genererInterne(null);
      if (crees > 0) LOG.info("{} loyer(s) dû(s) créé(s)", crees);
    } catch (RuntimeException failure) {
      // Une échéance manquée est reprise au prochain passage : l'application reste disponible.
      LOG.error("Génération des loyers impossible", failure);
    }
  }

  /** Reconduit les places sur la nouvelle année, puis crée les loyers de la période en cours. */
  @Transactional
  public int genererInterne(String placeId) {
    loyers.verrouiller(VERROU);
    LocalDate jour = LocalDate.now(ZoneOffset.UTC);
    int annee = jour.getYear();
    if (placeId == null) reconduire(annee);
    int crees = 0;
    for (Map<String, Object> place : loyers.placesALouer(annee, placeId)) {
      String libelle = libelle(Db.str(place, "periode"), jour);
      crees += loyers.creerLoyerSiAbsent(place.get("id"), place.get("tarif"), libelle, moisSeul(libelle), annee);
    }
    return crees;
  }

  private void reconduire(int annee) {
    int copiees = loyers.reconduirePlaces(annee);
    if (copiees > 0) LOG.info("{} place(s) reconduite(s) sur {}", copiees, annee);
  }
}
