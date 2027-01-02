package sn.ecole.communication.domain;

public enum StatutNotification {
  EN_ATTENTE,
  ENVOYEE,

  /** Le responsable ne doit plus être notifié (accès retiré, élève parti) : rien n'est parti. */
  ANNULEE
}
