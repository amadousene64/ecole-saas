package sn.ecole.viescolaire;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

/**
 * Absences d'un appel, pour prévenir les familles (module communication). Lu par une tâche de fond,
 * sans utilisateur connecté : jamais exposé par un contrôleur.
 */
public interface AbsencesSignalees {

  /**
   * Élèves absents à cet appel, dans son état actuel ; vide si la séance a été annulée depuis, ou
   * si tous sont là.
   */
  List<Absence> deLAppel(UUID appelId);

  /**
   * @param noteeLe dernier changement de cette absence : la saisie, ou la correction qui l'a
   *     ajoutée
   */
  record Absence(UUID inscriptionId, LocalDate date, LocalTime debut, Instant noteeLe) {}
}
