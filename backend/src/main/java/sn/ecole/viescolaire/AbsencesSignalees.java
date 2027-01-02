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
   * Élèves vus à cet appel (présents, ou arrivés en retard) et absents à aucun autre appel de la
   * journée, dans leur état actuel : l'absence annoncée plus tôt n'a plus lieu d'être. Vide si la
   * séance a été annulée.
   */
  List<Retour> revenus(UUID appelId);

  /**
   * @param arrivee heure d'arrivée d'un retard ; null s'il est présent
   */
  record Retour(UUID inscriptionId, LocalDate date, LocalTime debut, LocalTime arrivee) {}

  /**
   * @param noteeLe dernier changement de cette absence : la saisie, ou la correction qui l'a
   *     ajoutée
   */
  record Absence(UUID inscriptionId, LocalDate date, LocalTime debut, Instant noteeLe) {}
}
