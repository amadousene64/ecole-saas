package sn.ecole.emploidutemps.application;

/**
 * Expressions d'autorisation du module ; rôles de l'école courante seulement. Le surveillant est en
 * outre limité aux classes de ses cycles (périmètre).
 */
final class Droits {

  /** Semaine type, annulations à l'avance et en masse, jour non travaillé, remplaçant. */
  static final String GESTION = "hasAnyRole('DIRECTEUR','CENSEUR')";

  /** Lecture de la semaine type d'une classe (le secrétariat en lecture seule). */
  static final String LECTURE_SEMAINE =
      "hasAnyRole('DIRECTEUR','CENSEUR','SECRETARIAT','SURVEILLANT')";

  /** Séances d'une journée, avec le motif des annulations. */
  static final String LECTURE_SEANCES = "hasAnyRole('DIRECTEUR','CENSEUR','SURVEILLANT')";

  /**
   * Annuler une séance : le surveillant, une séance du jour de ses cycles, absence de l'enseignant.
   */
  static final String ANNULATION = "hasAnyRole('DIRECTEUR','CENSEUR','SURVEILLANT')";

  /** Son emploi du temps et ses séances (remplacements compris). */
  static final String ENSEIGNANT = "hasRole('ENSEIGNANT')";

  /**
   * Contrôles d'utilisation demandés par l'établissement avant de supprimer une matière, un créneau
   * ou une classe : les rôles qui peuvent les supprimer.
   */
  static final String UTILISATION = "hasAnyRole('DIRECTEUR','CENSEUR','SECRETARIAT')";

  private Droits() {}
}
