package sn.ecole.viescolaire.domain;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Totaux d'un élève à partir des appels des séances qui ont eu lieu.
 *
 * <ul>
 *   <li>durée d'absence : durée des séances manquées ;
 *   <li>demi-journées d'absence : matins ou après-midi où il est absent à une séance au moins et vu
 *       (présent ou en retard) à aucune ;
 *   <li>retards : leur nombre et le temps manqué avant l'arrivée.
 * </ul>
 *
 * @param signalees absences et retards, du plus récent au plus ancien
 */
public record Assiduite(
    int absences,
    int minutesAbsence,
    int demiJourneesAbsence,
    int retards,
    int minutesRetard,
    List<SeancePointee> signalees) {

  /** L'élève à une séance. {@code matiere} : null pour une demi-journée. */
  public record SeancePointee(
      UUID seanceId,
      LocalDate date,
      LocalTime debut,
      LocalTime fin,
      boolean matin,
      String matiere,
      String groupe,
      Pointage pointage) {}

  private record DemiJour(LocalDate date, boolean matin) {}

  public static Assiduite de(List<SeancePointee> seances) {
    int absences = 0;
    int retards = 0;
    long minutesAbsence = 0;
    long minutesRetard = 0;
    Set<DemiJour> absent = new HashSet<>();
    Set<DemiJour> vu = new HashSet<>();
    List<SeancePointee> signalees = new ArrayList<>();
    for (SeancePointee s : seances) {
      DemiJour demiJour = new DemiJour(s.date(), s.matin());
      switch (s.pointage().statut()) {
        case ABSENT -> {
          absences++;
          minutesAbsence += Duration.between(s.debut(), s.fin()).toMinutes();
          absent.add(demiJour);
          signalees.add(s);
        }
        case RETARD -> {
          retards++;
          minutesRetard += Duration.between(s.debut(), s.pointage().heureArrivee()).toMinutes();
          vu.add(demiJour);
          signalees.add(s);
        }
        case PRESENT -> vu.add(demiJour);
        case HORS_GROUPE -> {
          // Ni présent ni absent : ce cours ne le concerne pas.
        }
      }
    }
    absent.removeAll(vu);
    signalees.sort(
        Comparator.comparing(SeancePointee::date).thenComparing(SeancePointee::debut).reversed());
    return new Assiduite(
        absences,
        Math.toIntExact(minutesAbsence),
        absent.size(),
        retards,
        Math.toIntExact(minutesRetard),
        List.copyOf(signalees));
  }
}
