package sn.ecole.communication.domain;

/** Où en est l'école de son plafond de SMS du mois. */
public enum NiveauPlafond {
  NORMAL,

  /** 80 % ou plus : le directeur est alerté. */
  PROCHE,

  /** Plus aucune absence n'est annoncée ce mois-ci. */
  ATTEINT
}
