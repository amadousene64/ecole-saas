package sn.ecole.viescolaire.api;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;
import sn.ecole.viescolaire.domain.StatutPresence;

/**
 * Absences et retards d'un élève pour l'année en cours, du plus récent au plus ancien, et leurs
 * totaux. {@code demiJourneesAbsence} : matins ou après-midi où il n'est vu à aucun appel.
 */
public record AssiduiteDto(
    String annee,
    int absences,
    int minutesAbsence,
    int demiJourneesAbsence,
    int retards,
    int minutesRetard,
    List<SeanceManquee> seances) {

  public record SeanceManquee(
      UUID seanceId,
      LocalDate date,
      LocalTime debut,
      LocalTime fin,
      String matiere,
      String groupe,
      StatutPresence statut,
      LocalTime heureArrivee) {}
}
