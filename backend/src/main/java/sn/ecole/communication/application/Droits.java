package sn.ecole.communication.application;

/** Expressions d'autorisation du module ; rôles de l'école courante seulement. */
final class Droits {

  /** Messages envoyés aux familles. */
  static final String DIRECTION = "hasRole('DIRECTEUR')";

  private Droits() {}
}
