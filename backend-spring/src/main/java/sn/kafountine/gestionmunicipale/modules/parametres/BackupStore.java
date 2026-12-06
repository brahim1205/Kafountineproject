package sn.kafountine.gestionmunicipale.modules.parametres;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import sn.kafountine.gestionmunicipale.shared.persistence.Db;

/**
 * Sauvegardes applicatives (PrismaBackupStore côté Node) : instantané JSON des tables métier dans
 * « BackupRecord ». Le format est celui de Node (Decimal en chaîne, dates ISO), si bien qu'une
 * sauvegarde faite par l'un se restaure avec l'autre.
 */
public interface BackupStore {
  /** Sauvegarde enregistrée ; `snapshot` (le contenu JSON) n'est lu que lorsqu'on en a besoin. */
  record Sauvegarde(String id, String filename, Integer size, String snapshot, Instant restoredAt, Instant createdAt, Instant updatedAt) {
    static Sauvegarde depuis(Map<String, Object> r) {
      if (r == null) return null;
      return new Sauvegarde(Db.str(r, "id"), Db.str(r, "filename"), r.get("size") instanceof Number n ? n.intValue() : null, Db.str(r, "snapshot"),
          Db.date(r, "restoredAt"), Db.date(r, "createdAt"), Db.date(r, "updatedAt"));
    }
  }

  /** Sauvegardes, les plus récentes d'abord, sans leur contenu. */
  List<Sauvegarde> list();

  Sauvegarde findByFilename(String filename);

  Sauvegarde create(String filename);

  void restore(Sauvegarde backup);
}
