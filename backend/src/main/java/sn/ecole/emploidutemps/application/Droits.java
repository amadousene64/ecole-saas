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

  /**
   * Le surveillant : séances du jour des classes de ses cycles, et annulation d'une séance du jour
   * pour absence de l'enseignant.
   */
  static final String SURVEILLANCE = "hasRole('SURVEILLANT')";

  /** Son emploi du temps et ses séances (remplacements compris). */
  static final String ENSEIGNANT = "hasRole('ENSEIGNANT')";

  /** Lecture d'une séance pour son appel ; l'appel vérifie que c'est bien à cet utilisateur. */
  static final String APPEL = "hasAnyRole('DIRECTEUR','CENSEUR','SURVEILLANT','ENSEIGNANT')";

  /** Séances tenues, pour l'assiduité d'un élève. */
  static final String ASSIDUITE = "hasAnyRole('DIRECTEUR','CENSEUR')";

  /** Suivi des appels : toute l'école, ou les cycles du surveillant. */
  static final String SUIVI = "hasAnyRole('DIRECTEUR','CENSEUR','SURVEILLANT')";

  /**
   * Contrôles d'utilisation demandés par l'établissement avant de supprimer une matière, un créneau
   * ou une classe : les rôles qui peuvent les supprimer.
   */
  static final String UTILISATION = "hasAnyRole('DIRECTEUR','CENSEUR','SECRETARIAT')";

  private Droits() {}
}
