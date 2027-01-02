package sn.ecole.viescolaire.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import sn.ecole.viescolaire.domain.Assiduite.SeancePointee;

class AssiduiteTest {

  private static final LocalDate LUNDI = LocalDate.of(2026, 11, 2);
  private static final Pointage ABSENT = new Pointage(StatutPresence.ABSENT, null);
  private static final Pointage HORS_GROUPE = new Pointage(StatutPresence.HORS_GROUPE, null);

  private static SeancePointee seance(LocalDate date, int debut, int fin, Pointage pointage) {
    return new SeancePointee(
        UUID.randomUUID(),
        date,
        LocalTime.of(debut, 0),
        LocalTime.of(fin, 0),
        debut < 13,
        "Maths",
        null,
        pointage);
  }

  @Test
  void uneDemiJourneeCompteSiLEleveNEstVuAAucuneSeance() {
    Assiduite a =
        Assiduite.de(
            List.of(
                // Lundi matin manqué en entier ; l'autre demi-groupe ne le concerne pas.
                seance(LUNDI, 8, 10, ABSENT),
                seance(LUNDI, 10, 11, ABSENT),
                seance(LUNDI, 11, 12, HORS_GROUPE),
                // Lundi après-midi : absent, puis présent.
                seance(LUNDI, 15, 16, ABSENT),
                seance(LUNDI, 16, 17, Pointage.PRESENT)));
    assertThat(a.absences()).isEqualTo(3);
    assertThat(a.minutesAbsence()).isEqualTo(240);
    assertThat(a.demiJourneesAbsence()).isEqualTo(1);
  }

  @Test
  void unRetardCompteLeTempsManqueEtVautPresencePourLaDemiJournee() {
    Pointage retard = new Pointage(StatutPresence.RETARD, LocalTime.of(8, 25));
    Assiduite a =
        Assiduite.de(
            List.of(
                seance(LUNDI, 8, 10, retard),
                seance(LUNDI, 10, 12, ABSENT),
                seance(LUNDI.plusDays(1), 8, 10, ABSENT)));
    assertThat(a.retards()).isEqualTo(1);
    assertThat(a.minutesRetard()).isEqualTo(25);
    assertThat(a.demiJourneesAbsence()).isEqualTo(1);
    // Du plus récent au plus ancien.
    assertThat(a.signalees())
        .extracting(s -> s.date().getDayOfMonth() + " " + s.debut())
        .containsExactly("3 08:00", "2 10:00", "2 08:00");
  }

  @Test
  void sansAbsenceToutEstAZero() {
    Assiduite a = Assiduite.de(List.of(seance(LUNDI, 8, 10, Pointage.PRESENT)));
    assertThat(a).isEqualTo(new Assiduite(0, 0, 0, 0, 0, List.of()));
  }
}
