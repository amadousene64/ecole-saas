package sn.ecole.emploidutemps.api;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Nouvelle version de la semaine type d'une classe, valable à partir de {@code valableDu} (au plus
 * tôt demain ; aujourd'hui pour la première version de la classe). Une liste vide arrête les cours.
 */
public record PublicationRequete(
    @NotNull LocalDate valableDu,
    @NotNull @Size(max = 200) List<@Valid @NotNull CoursPublie> cours) {

  /** {@code salleId} : facultative (sinon celle de la classe) ; {@code groupe} : demi-groupe. */
  public record CoursPublie(
      @NotNull DayOfWeek jour,
      @NotNull UUID creneauId,
      @NotNull UUID matiereId,
      UUID salleId,
      @Size(max = 30) String groupe) {}
}
