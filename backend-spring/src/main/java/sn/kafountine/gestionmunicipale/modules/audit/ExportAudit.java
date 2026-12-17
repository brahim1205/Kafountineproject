package sn.kafountine.gestionmunicipale.modules.audit;

import sn.kafountine.gestionmunicipale.shared.validation.Annee;

/** Corps de POST /api/v1/audit/export : année du journal, l'année en cours par défaut. */
public record ExportAudit(@Annee Integer year) {}
