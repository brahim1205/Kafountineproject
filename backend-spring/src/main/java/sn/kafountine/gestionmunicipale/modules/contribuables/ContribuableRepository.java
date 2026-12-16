package sn.kafountine.gestionmunicipale.modules.contribuables;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/** Accès SQL aux fiches "Contribuable". */
public interface ContribuableRepository {
  /** Éléments rattachés à un contribuable, qui empêchent d'effacer sa fiche. */
  record Rattachements(long tickets, long etatCivil, long urbanisme, long motos) {}

  Contribuable parId(String id);

  Contribuable parNin(String nin);

  /** Fiche portant ce numéro, quelle que soit son écriture (espaces, indicatif +221). */
  Contribuable parTelephone(String telephone);

  List<Contribuable> page(String search, Boolean isActive, int limit, long offset);

  long compter(String search, Boolean isActive);

  /** Insère la fiche ; les clés de `valeurs` sont les colonnes (id, nin, nom… isActive). */
  void inserer(Map<String, Object> valeurs, Instant now);

  /** Met à jour les colonnes données (noms fixés par le service). */
  void modifier(String id, Map<String, Object> colonnes, Instant updatedAt);

  Rattachements rattachements(String id);

  void supprimer(String id);
}
