package sn.ecole.emploidutemps.domain;

/**
 * Cause d'une annulation. {@code ABSENCE_ENSEIGNANT} : la seule qu'un surveillant peut saisir ;
 * {@code ANNULATION_GROUPEE} : annulation en masse (grève, sortie) ; {@code JOUR_NON_TRAVAILLE} :
 * fête décrétée, la journée entière.
 */
public enum CauseAnnulation {
  ABSENCE_ENSEIGNANT,
  AUTRE,
  ANNULATION_GROUPEE,
  JOUR_NON_TRAVAILLE
}
