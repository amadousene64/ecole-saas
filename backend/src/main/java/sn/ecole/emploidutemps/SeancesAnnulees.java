package sn.ecole.emploidutemps;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Événement de domaine : des séances d'une journée viennent d'être annulées. Publié dans la
 * transaction de l'annulation. {@code jourNonTravaille} : la journée entière est déclarée non
 * travaillée ; l'appel (PR 4) neutralise alors les absences déjà saisies et n'envoie aucune
 * notification d'absence.
 */
public record SeancesAnnulees(LocalDate date, List<UUID> seances, boolean jourNonTravaille) {

  public SeancesAnnulees {
    seances = List.copyOf(seances);
  }
}
