package sn.ecole.emploidutemps;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Événement de domaine : des séances d'une journée viennent d'être annulées ou retirées. Publié
 * dans la transaction du changement. {@code jourNonTravaille} : la journée entière est déclarée non
 * travaillée, ou devient chômée dans le calendrier.
 *
 * <p>Les absences déjà saisies cessent de compter sans attendre cet événement : elles se lisent
 * avec {@link SeancesScolaires#tenues}. Il servira aux notifications (ne pas envoyer, ou corriger).
 */
public record SeancesAnnulees(LocalDate date, List<UUID> seances, boolean jourNonTravaille) {

  public SeancesAnnulees {
    seances = List.copyOf(seances);
  }
}
