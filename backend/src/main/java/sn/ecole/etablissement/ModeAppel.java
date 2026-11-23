package sn.ecole.etablissement;

/**
 * Mode d'appel d'un cycle. {@code DEMI_JOURNEE} : le maître titulaire fait l'appel le matin et
 * l'après-midi, sans emploi du temps par matière (élémentaire). {@code SEANCE} : un appel par cours
 * de l'emploi du temps (moyen, secondaire).
 */
public enum ModeAppel {
  DEMI_JOURNEE,
  SEANCE
}
