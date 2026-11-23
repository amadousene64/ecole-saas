package sn.ecole.emploidutemps.api;

import jakarta.validation.constraints.Size;
import sn.ecole.emploidutemps.domain.CauseAnnulation;

/**
 * Annulation d'une séance. {@code cause} : ABSENCE_ENSEIGNANT ou AUTRE (AUTRE par défaut ; le
 * surveillant : ABSENCE_ENSEIGNANT seulement). {@code motif} : obligatoire, sauf pour le
 * surveillant (« Absence de l'enseignant » par défaut).
 */
public record AnnulationRequete(CauseAnnulation cause, @Size(max = 200) String motif) {}
