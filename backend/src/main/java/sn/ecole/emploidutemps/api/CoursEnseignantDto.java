package sn.ecole.emploidutemps.api;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.UUID;
import sn.ecole.emploidutemps.domain.DemiJournee;

/** Un cours de la semaine d'un enseignant, ou une demi-journée de maître titulaire. */
public record CoursEnseignantDto(
    DayOfWeek jour,
    LocalTime debut,
    LocalTime fin,
    UUID classeId,
    String classe,
    UUID matiereId,
    String matiere,
    String salle,
    String groupe,
    DemiJournee demiJournee) {}
