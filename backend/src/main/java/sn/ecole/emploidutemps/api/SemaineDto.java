package sn.ecole.emploidutemps.api;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;
import sn.ecole.etablissement.CodeCycle;
import sn.ecole.etablissement.ModeAppel;

/**
 * Semaine type d'une classe : la version en vigueur à la date demandée et la suivante si elle est
 * déjà publiée (nulles s'il n'y en a pas). {@code jeton} : à renvoyer en If-Match pour publier.
 * {@code alertes} : conflits d'enseignant apparus après la publication.
 */
public record SemaineDto(
    UUID classeId,
    String classe,
    CodeCycle codeCycle,
    ModeAppel modeAppel,
    int jeton,
    Version enVigueur,
    Version aVenir,
    List<String> alertes) {

  public record Version(UUID id, LocalDate valableDu, LocalDate valableAu, List<Cours> cours) {}

  public record Cours(
      UUID id,
      DayOfWeek jour,
      UUID creneauId,
      LocalTime debut,
      LocalTime fin,
      UUID matiereId,
      String matiere,
      UUID salleId,
      String salle,
      String groupe,
      UUID enseignantId,
      String enseignant) {}
}
