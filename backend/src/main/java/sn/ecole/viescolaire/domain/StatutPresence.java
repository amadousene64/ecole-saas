package sn.ecole.viescolaire.domain;

/** Ce que l'appel dit d'un élève. */
public enum StatutPresence {
  PRESENT,
  ABSENT,

  /** Arrivé après le début, avec son heure d'arrivée. */
  RETARD,

  /** Élève d'un autre demi-groupe : ni présent ni absent, il ne compte pas. */
  HORS_GROUPE
}
