package sn.ecole.emploidutemps;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import sn.ecole.etablissement.CodeCycle;

/**
 * Lecture des séances pour l'appel (module vie scolaire). Aucun contrôle de périmètre ici : le
 * module appelant compare {@link SeanceScolaire#enseignantId()} à l'utilisateur, et refuse de la
 * même façon une séance inconnue et la séance d'un autre.
 */
public interface SeancesScolaires {

  Optional<SeanceScolaire> seance(UUID id);

  /**
   * Comme {@link #seance}, sous un verrou tenu jusqu'à la fin de la transaction : deux saisies du
   * même appel, ou une saisie et une annulation, passent l'une après l'autre.
   */
  Optional<SeanceScolaire> verrouiller(UUID id);

  /**
   * Séances de la journée (aujourd'hui par défaut) dont l'utilisateur connecté fait l'appel,
   * remplacements compris.
   */
  List<SeanceScolaire> aMaCharge(LocalDate date);

  /**
   * Séances d'une journée, aujourd'hui par défaut, que l'utilisateur connecté suit : toute l'école
   * pour la direction et le censeur, les classes de ses cycles pour le surveillant. Vide pour une
   * journée à venir ou hors de l'année en cours.
   */
  List<SeanceScolaire> aSurveiller(LocalDate date);

  /**
   * Vrai si l'utilisateur connecté suit cette séance (mêmes règles que {@link #aSurveiller}), et si
   * elle est de l'année en cours.
   */
  boolean surveille(SeanceScolaire seance);

  /**
   * Vrai si la séance existe encore et n'est pas annulée. Pour une tâche de fond, sans utilisateur
   * connecté.
   */
  boolean estTenue(UUID id);

  /**
   * Parmi ces séances, celles qui ont eu lieu, par date et heure. Une séance annulée, d'un jour non
   * travaillé, ou retirée parce que le jour est devenu chômé n'y est pas : ses absences ne comptent
   * plus.
   */
  List<SeanceTenue> tenues(Collection<UUID> ids);

  /**
   * @param matiere null pour une demi-journée
   * @param matin avant l'heure de séparation des demi-journées du cycle
   */
  record SeanceTenue(
      UUID id,
      LocalDate date,
      LocalTime debut,
      LocalTime fin,
      String matiere,
      String groupe,
      boolean matin) {}

  /**
   * @param matiereId null pour une demi-journée
   * @param groupe demi-groupe, ou null pour toute la classe
   * @param prevue faux si la séance est annulée
   * @param enseignantId celui qui fait l'appel : le remplaçant s'il y en a un, sinon l'enseignant
   *     affecté ce jour-là ; null si personne n'est affecté
   * @param enseignant nom affiché de celui qui fait l'appel, ou null
   * @param remplacee un remplaçant est désigné
   */
  record SeanceScolaire(
      UUID id,
      UUID anneeId,
      UUID classeId,
      String classe,
      CodeCycle codeCycle,
      LocalDate date,
      LocalTime debut,
      LocalTime fin,
      UUID matiereId,
      String matiere,
      String salle,
      String groupe,
      boolean prevue,
      UUID enseignantId,
      String enseignant,
      boolean remplacee) {}
}
