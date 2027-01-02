package sn.ecole.viescolaire.application;

/** Expressions d'autorisation du module ; rôles de l'école courante seulement. */
final class Droits {

  /**
   * L'enseignant fait l'appel de ses propres séances (remplacements compris) : le service vérifie
   * en plus que la séance est bien la sienne.
   */
  static final String ENSEIGNANT = "hasRole('ENSEIGNANT')";

  /** Suivi des appels et contacts des absents : toute l'école, ou les cycles du surveillant. */
  static final String VIE_SCOLAIRE = "hasAnyRole('DIRECTEUR','CENSEUR','SURVEILLANT')";

  /**
   * L'enseignant pour ses séances, la vie scolaire pour celles qu'elle suit : le service vérifie
   * lequel des deux s'applique.
   */
  static final String APPEL = "hasAnyRole('DIRECTEUR','CENSEUR','SURVEILLANT','ENSEIGNANT')";

  /** Assiduité d'un élève, sur sa fiche : ni le secrétariat, ni le comptable. */
  static final String ASSIDUITE = "hasAnyRole('DIRECTEUR','CENSEUR')";

  private Droits() {}
}
