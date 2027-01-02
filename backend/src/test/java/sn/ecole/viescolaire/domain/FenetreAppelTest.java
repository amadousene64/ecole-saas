package sn.ecole.viescolaire.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class FenetreAppelTest {

  private static final LocalDate JOUR = LocalDate.of(2026, 11, 4);
  private static final FenetreAppel HUIT_HEURES = new FenetreAppel(JOUR, LocalTime.of(8, 0));

  @ParameterizedTest
  @CsvSource({
    "2026-11-03T23:00, PAS_OUVERT, false",
    "2026-11-04T07:49, PAS_OUVERT, false",
    "2026-11-04T07:50, A_FAIRE, true",
    "2026-11-04T08:14, A_FAIRE, true",
    "2026-11-04T08:15, EN_RETARD, true",
    "2026-11-04T23:59, EN_RETARD, true",
    "2026-11-05T00:00, NON_FAIT, false"
  })
  void lAppelOuvreDixMinutesAvantEtSeFermeAMinuit(
      LocalDateTime maintenant, EtatAppel attendu, boolean ouverte) {
    EtatAppel etat = HUIT_HEURES.etat(true, false, maintenant);
    assertThat(etat).isEqualTo(attendu);
    assertThat(HUIT_HEURES.ouverte(etat, maintenant, false)).isEqualTo(ouverte);
  }

  @Test
  void unAppelFaitSeCorrigeJusquALaFinDeLaJournee() {
    LocalDateTime soir = JOUR.atTime(23, 59);
    LocalDateTime lendemain = JOUR.plusDays(1).atStartOfDay();
    assertThat(HUIT_HEURES.etat(true, true, lendemain)).isEqualTo(EtatAppel.FAIT);
    assertThat(HUIT_HEURES.ouverte(EtatAppel.FAIT, soir, false)).isTrue();
    assertThat(HUIT_HEURES.ouverte(EtatAppel.FAIT, lendemain, false)).isFalse();
  }

  @Test
  void laVieScolaireFaitOuCorrigeAussiLesJoursSuivants() {
    LocalDateTime lendemain = JOUR.plusDays(1).atTime(9, 0);
    assertThat(HUIT_HEURES.ouverte(EtatAppel.FAIT, lendemain, true)).isTrue();
    assertThat(HUIT_HEURES.ouverte(EtatAppel.NON_FAIT, lendemain, true)).isTrue();
    assertThat(HUIT_HEURES.ouverte(EtatAppel.ANNULE, lendemain, true)).isFalse();
    assertThat(HUIT_HEURES.ouverte(EtatAppel.PAS_OUVERT, JOUR.atTime(7, 0), true)).isFalse();
    assertThat(HUIT_HEURES.passee(JOUR.atTime(23, 59))).isFalse();
    assertThat(HUIT_HEURES.passee(lendemain)).isTrue();
  }

  @ParameterizedTest
  @CsvSource({
    "2026-11-04T07:50, 08:00",
    "2026-11-04T08:05, 08:15",
    "2026-11-04T09:55, 10:00",
    "2026-11-04T23:55, 10:00"
  })
  void unRetardNEstPasDansLeFutur(LocalDateTime maintenant, LocalTime attendue) {
    assertThat(HUIT_HEURES.derniereArrivee(LocalTime.of(10, 0), maintenant)).isEqualTo(attendue);
  }

  @Test
  void uneSeanceAnnuleeNAttendAucunAppel() {
    LocalDateTime pendant = JOUR.atTime(8, 30);
    assertThat(HUIT_HEURES.etat(false, false, pendant)).isEqualTo(EtatAppel.ANNULE);
    assertThat(HUIT_HEURES.etat(false, true, pendant)).isEqualTo(EtatAppel.ANNULE);
    assertThat(HUIT_HEURES.ouverte(EtatAppel.ANNULE, pendant, true)).isFalse();
  }
}
