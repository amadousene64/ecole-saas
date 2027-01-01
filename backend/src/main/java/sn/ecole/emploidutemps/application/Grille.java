package sn.ecole.emploidutemps.application;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import sn.ecole.emploidutemps.domain.DemiJournee;
import sn.ecole.etablissement.ReferentielScolaire.CreneauScolaire;
import sn.ecole.etablissement.ReferentielScolaire.CycleScolaire;

/** Demi-journées d'un cycle à appel par demi-journée, tirées de sa grille horaire. */
final class Grille {

  /** Bornes d'une demi-journée : premier début, dernière fin de ses créneaux de cours. */
  record Plage(DemiJournee demiJournee, LocalTime debut, LocalTime fin) {}

  private Grille() {}

  /**
   * Matin : les créneaux de cours actifs du jour qui commencent avant l'heure de séparation du
   * cycle ; après-midi : les autres. Une demi-journée sans créneau de cours n'a pas de séance.
   */
  static List<Plage> demiJournees(
      CycleScolaire cycle, Collection<CreneauScolaire> creneaux, DayOfWeek jour) {
    LocalTime[] matin = {null, null};
    LocalTime[] apresMidi = {null, null};
    for (CreneauScolaire c : creneaux) {
      if (!c.cycleId().equals(cycle.id())
          || !c.cours()
          || !c.actif()
          || !c.jours().contains(jour)) {
        continue;
      }
      LocalTime[] plage = c.debut().isBefore(cycle.separation()) ? matin : apresMidi;
      plage[0] = plage[0] == null || c.debut().isBefore(plage[0]) ? c.debut() : plage[0];
      plage[1] = plage[1] == null || c.fin().isAfter(plage[1]) ? c.fin() : plage[1];
    }
    List<Plage> plages = new ArrayList<>();
    if (matin[0] != null) {
      plages.add(new Plage(DemiJournee.MATIN, matin[0], matin[1]));
    }
    if (apresMidi[0] != null) {
      plages.add(new Plage(DemiJournee.APRES_MIDI, apresMidi[0], apresMidi[1]));
    }
    return plages;
  }
}
