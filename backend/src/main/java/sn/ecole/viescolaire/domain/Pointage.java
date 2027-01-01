package sn.ecole.viescolaire.domain;

import java.time.LocalTime;
import java.util.Objects;
import sn.ecole.shared.domain.ErreurMetier;
import sn.ecole.shared.domain.TypeErreur;

/** Statut d'un élève et, pour un retard seulement, son heure d'arrivée. */
public record Pointage(StatutPresence statut, LocalTime heureArrivee) {

  public static final Pointage PRESENT = new Pointage(StatutPresence.PRESENT, null);

  public Pointage {
    Objects.requireNonNull(statut);
    if ((statut == StatutPresence.RETARD) != (heureArrivee != null)) {
      throw new IllegalArgumentException("Une heure d'arrivée va avec un retard, et lui seul.");
    }
  }

  /**
   * Contrôle une saisie pour une séance donnée.
   *
   * @param demiGroupe la séance concerne un demi-groupe : « hors du groupe » a un sens
   */
  public static Pointage valider(
      StatutPresence statut,
      LocalTime heureArrivee,
      LocalTime debut,
      LocalTime fin,
      boolean demiGroupe) {
    if (statut == null) {
      throw invalide("STATUT_REQUIS", "Indiquez le statut de chaque élève.");
    }
    if (statut == StatutPresence.HORS_GROUPE && !demiGroupe) {
      throw invalide(
          "STATUT_INVALIDE", "« Pas dans ce groupe » ne vaut que pour un cours en demi-groupe.");
    }
    if (statut != StatutPresence.RETARD) {
      return new Pointage(statut, null);
    }
    if (heureArrivee == null || heureArrivee.isBefore(debut) || heureArrivee.isAfter(fin)) {
      throw invalide(
          "HEURE_ARRIVEE_INVALIDE",
          "L'heure d'arrivée d'un retard est comprise entre " + debut + " et " + fin + ".");
    }
    return new Pointage(statut, heureArrivee);
  }

  private static ErreurMetier invalide(String code, String message) {
    return new ErreurMetier(code, TypeErreur.INVALIDE, message);
  }
}
