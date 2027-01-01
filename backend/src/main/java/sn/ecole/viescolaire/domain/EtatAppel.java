package sn.ecole.viescolaire.domain;

/** Où en est l'appel d'une séance. */
public enum EtatAppel {
  /** Séance annulée : aucun appel attendu. */
  ANNULE,

  /** Trop tôt : l'appel ouvre peu avant le début. */
  PAS_OUVERT,
  A_FAIRE,

  /** La séance a commencé depuis un moment et l'appel manque. */
  EN_RETARD,
  FAIT,

  /** La journée est passée sans appel. */
  NON_FAIT
}
