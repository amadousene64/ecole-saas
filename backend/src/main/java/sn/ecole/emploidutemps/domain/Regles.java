package sn.ecole.emploidutemps.domain;

import java.time.LocalTime;
import sn.ecole.shared.domain.ErreurMetier;
import sn.ecole.shared.domain.TypeErreur;

/** Contrôles de saisie communs aux entités du module. */
public final class Regles {

  public static final int GROUPE_MAX = 30;
  public static final int MOTIF_MAX = 200;

  private Regles() {}

  /** Groupe facultatif (demi-groupe) : espaces retirés, vide = toute la classe. */
  public static String groupe(String valeur) {
    if (valeur == null || valeur.isBlank()) {
      return null;
    }
    String propre = valeur.strip().replaceAll("\\s+", " ");
    if (propre.length() > GROUPE_MAX) {
      throw invalide(
          "GROUPE_INVALIDE", "Le nom du groupe fait au plus " + GROUPE_MAX + " caractères.");
    }
    return propre;
  }

  /** Motif obligatoire d'une annulation ou d'un jour non travaillé. */
  public static String motif(String valeur) {
    if (valeur == null || valeur.isBlank()) {
      throw invalide("MOTIF_REQUIS", "Le motif est obligatoire.");
    }
    String propre = valeur.strip();
    if (propre.length() > MOTIF_MAX) {
      throw invalide("MOTIF_INVALIDE", "Le motif fait au plus " + MOTIF_MAX + " caractères.");
    }
    return propre;
  }

  /** Les deux plages horaires d'un même jour se recouvrent (bornes de fin exclues). */
  public static boolean chevauchent(
      LocalTime debut, LocalTime fin, LocalTime autreDebut, LocalTime autreFin) {
    return debut.isBefore(autreFin) && autreDebut.isBefore(fin);
  }

  /** Deux cours d'une même classe peuvent partager un créneau s'ils ont deux groupes différents. */
  public static boolean groupesCompatibles(String groupe, String autre) {
    return groupe != null && autre != null && !groupe.equalsIgnoreCase(autre);
  }

  static ErreurMetier invalide(String code, String message) {
    return new ErreurMetier(code, TypeErreur.INVALIDE, message);
  }

  static ErreurMetier conflit(String code, String message) {
    return new ErreurMetier(code, TypeErreur.CONFLIT, message);
  }
}
