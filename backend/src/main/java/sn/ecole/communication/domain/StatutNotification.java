package sn.ecole.communication.domain;

public enum StatutNotification {
  EN_ATTENTE,
  ENVOYEE,

  /**
   * Rien n'est parti : absence corrigée ou séance annulée entre-temps, responsable à ne plus
   * notifier, élève parti, ou trop tard pour l'envoyer.
   */
  ANNULEE,

  /** La passerelle a refusé toutes les tentatives. */
  ECHEC
}
