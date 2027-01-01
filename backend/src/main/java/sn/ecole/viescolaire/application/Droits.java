package sn.ecole.viescolaire.application;

/** Expressions d'autorisation du module ; rôles de l'école courante seulement. */
final class Droits {

  /**
   * L'enseignant fait l'appel de ses propres séances (remplacements compris) : le service vérifie
   * en plus que la séance est bien la sienne.
   */
  static final String ENSEIGNANT = "hasRole('ENSEIGNANT')";

  private Droits() {}
}
