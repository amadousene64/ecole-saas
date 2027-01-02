package sn.ecole.communication.domain;

import java.util.EnumSet;
import java.util.Set;

/** Une notification non partie (ANNULEE, PLAFOND) laisse la place à une autre le même jour. */
public enum StatutNotification {
  EN_ATTENTE,
  ENVOYEE,

  /**
   * Rien n'est parti : absence corrigée ou séance annulée entre-temps, responsable à ne plus
   * notifier, élève parti, ou trop tard pour l'envoyer.
   */
  ANNULEE,

  /** La passerelle a refusé toutes les tentatives. */
  ECHEC,

  /** Le plafond de SMS du mois était atteint : rien n'est parti. */
  PLAFOND;

  public static final Set<StatutNotification> SANS_SUITE = EnumSet.of(ANNULEE, PLAFOND);
}
