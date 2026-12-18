package sn.kafountine.gestionmunicipale.modules.formations;

import jakarta.validation.constraints.NotNull;

/** Corps de POST /api/v1/jeunes/{id}/formations/{formationId}/presences : présent ou absent ce jour-là. */
public record Pointage(@NotNull(message = "Entrée invalide : booléen attendu, indéfini reçu") Boolean present) {}
