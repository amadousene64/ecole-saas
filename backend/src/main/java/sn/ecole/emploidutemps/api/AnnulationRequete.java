package sn.ecole.emploidutemps.api;

import jakarta.validation.constraints.Size;
import sn.ecole.emploidutemps.domain.CauseAnnulation;

/**
 * Annulation d'une séance (direction, censeur). {@code cause} : ABSENCE_ENSEIGNANT ou AUTRE (AUTRE
 * par défaut). {@code motif} : obligatoire.
 */
public record AnnulationRequete(CauseAnnulation cause, @Size(max = 200) String motif) {}
