package sn.ecole.emploidutemps.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import sn.ecole.shared.domain.ErreurMetier;

/** Règles d'une séance, d'un cours de semaine type et d'une version. */
class SeanceTest {

  private static final UUID ANNEE = UUID.randomUUID();
  private static final UUID CLASSE = UUID.randomUUID();
  private static final UUID CRENEAU = UUID.randomUUID();
  private static final UUID MATIERE = UUID.randomUUID();
  private static final LocalDate MERCREDI = LocalDate.of(2026, 11, 4);

  private static CoursType cours(DayOfWeek jour, UUID creneau, String groupe) {
    return CoursType.creer(UUID.randomUUID(), jour, creneau, MATIERE, null, groupe);
  }

  private static Seance seance(String groupe) {
    return Seance.deCours(
        ANNEE,
        CLASSE,
        MERCREDI,
        LocalTime.of(8, 0),
        LocalTime.of(10, 0),
        cours(DayOfWeek.WEDNESDAY, CRENEAU, groupe));
  }

  private static String code(Runnable action) {
    try {
      action.run();
      return null;
    } catch (ErreurMetier e) {
      return e.code();
    }
  }

  @Test
  void annulationMotifObligatoireUneSeuleFoisSaufJourNonTravaille() {
    Seance s = seance(null);
    assertThat(code(() -> s.annuler(CauseAnnulation.AUTRE, "  "))).isEqualTo("MOTIF_REQUIS");
    assertThat(code(() -> s.annuler(CauseAnnulation.AUTRE, "x".repeat(201))))
        .isEqualTo("MOTIF_INVALIDE");
    s.annuler(CauseAnnulation.ABSENCE_ENSEIGNANT, " Malade ");
    assertThat(s.getMotifAnnulation()).isEqualTo("Malade");
    assertThat(code(() -> s.annuler(CauseAnnulation.AUTRE, "Encore")))
        .isEqualTo("SEANCE_DEJA_ANNULEE");
    s.annuler(CauseAnnulation.JOUR_NON_TRAVAILLE, "Tabaski");
    assertThat(s.getCauseAnnulation()).isEqualTo(CauseAnnulation.JOUR_NON_TRAVAILLE);
    assertThat(code(s::retablir)).isEqualTo("SEANCE_JOUR_NON_TRAVAILLE");
  }

  @Test
  void retablirEffaceLaCauseEtLeMotif() {
    Seance s = seance(null);
    assertThat(code(s::retablir)).isEqualTo("SEANCE_NON_ANNULEE");
    s.annuler(CauseAnnulation.AUTRE, "Sortie");
    s.retablir();
    assertThat(s.estPrevue()).isTrue();
    assertThat(s.getCauseAnnulation()).isNull();
    assertThat(s.getMotifAnnulation()).isNull();
  }

  @Test
  void unRemplacantSeulementPourUneSeancePrevue() {
    Seance s = seance(null);
    UUID remplacant = UUID.randomUUID();
    s.designerRemplacant(remplacant);
    assertThat(s.getRemplacantId()).isEqualTo(remplacant);
    s.retirerRemplacant();
    assertThat(s.getRemplacantId()).isNull();
    s.annuler(CauseAnnulation.AUTRE, "Sortie");
    assertThat(code(() -> s.designerRemplacant(remplacant))).isEqualTo("SEANCE_ANNULEE");
  }

  @Test
  void horairesCommenceeTermineeEtChevauchement() {
    Seance s = seance(null);
    assertThat(s.aCommenceA(LocalDateTime.of(MERCREDI, LocalTime.of(7, 59)))).isFalse();
    assertThat(s.aCommenceA(LocalDateTime.of(MERCREDI, LocalTime.of(8, 0)))).isTrue();
    assertThat(s.estTermineeA(LocalDateTime.of(MERCREDI, LocalTime.of(9, 59)))).isFalse();
    assertThat(s.estTermineeA(LocalDateTime.of(MERCREDI, LocalTime.of(10, 0)))).isTrue();
    Seance suivante =
        Seance.demiJournee(
            ANNEE, CLASSE, MERCREDI, DemiJournee.MATIN, LocalTime.of(10, 0), LocalTime.of(12, 0));
    assertThat(s.chevauche(suivante)).isFalse();
    Seance recouvre =
        Seance.demiJournee(
            ANNEE, CLASSE, MERCREDI, DemiJournee.MATIN, LocalTime.of(9, 0), LocalTime.of(12, 0));
    assertThat(s.chevauche(recouvre)).isTrue();
    assertThatThrownBy(
            () ->
                Seance.demiJournee(
                    ANNEE, CLASSE, MERCREDI, DemiJournee.MATIN, LocalTime.NOON, LocalTime.NOON))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void uneSeanceCorrespondAuCoursDuMemeJourCreneauMatiereEtGroupe() {
    Seance s = seance("Espagnol");
    assertThat(s.correspondA(cours(DayOfWeek.WEDNESDAY, CRENEAU, "Espagnol"))).isTrue();
    assertThat(s.correspondA(cours(DayOfWeek.WEDNESDAY, CRENEAU, "Arabe"))).isFalse();
    assertThat(s.correspondA(cours(DayOfWeek.THURSDAY, CRENEAU, "Espagnol"))).isFalse();
    assertThat(s.correspondA(cours(DayOfWeek.WEDNESDAY, UUID.randomUUID(), "Espagnol"))).isFalse();
  }

  @Test
  void deuxCoursSurUnCreneauSeulementAvecDeuxGroupesDifferents() {
    assertThat(
            cours(DayOfWeek.MONDAY, CRENEAU, null)
                .occupeLaMemePlace(cours(DayOfWeek.MONDAY, CRENEAU, "Espagnol")))
        .isTrue();
    assertThat(
            cours(DayOfWeek.MONDAY, CRENEAU, "LV2")
                .occupeLaMemePlace(cours(DayOfWeek.MONDAY, CRENEAU, " lv2 ")))
        .isTrue();
    assertThat(
            cours(DayOfWeek.MONDAY, CRENEAU, "Espagnol")
                .occupeLaMemePlace(cours(DayOfWeek.MONDAY, CRENEAU, "Arabe")))
        .isFalse();
    assertThat(
            cours(DayOfWeek.MONDAY, CRENEAU, null)
                .occupeLaMemePlace(cours(DayOfWeek.TUESDAY, CRENEAU, null)))
        .isFalse();
    assertThat(cours(DayOfWeek.MONDAY, CRENEAU, "   ").getGroupe()).isNull();
    assertThat(code(() -> cours(DayOfWeek.MONDAY, CRENEAU, "x".repeat(31))))
        .isEqualTo("GROUPE_INVALIDE");
  }

  @Test
  void uneVersionVautDeSonDebutJusquaSaFinExclue() {
    SemaineType v = SemaineType.publier(ANNEE, CLASSE, MERCREDI);
    assertThat(v.estEnVigueurLe(MERCREDI.minusDays(1))).isFalse();
    assertThat(v.estEnVigueurLe(MERCREDI.plusYears(1))).isTrue();
    v.terminerAu(MERCREDI.plusDays(2));
    assertThat(v.estEnVigueurLe(MERCREDI.plusDays(1))).isTrue();
    assertThat(v.estEnVigueurLe(MERCREDI.plusDays(2))).isFalse();
    assertThat(v.valeEncoreLe(MERCREDI.plusDays(1))).isTrue();
    assertThat(v.valeEncoreLe(MERCREDI.plusDays(2))).isFalse();
    assertThatThrownBy(() -> v.terminerAu(MERCREDI)).isInstanceOf(IllegalArgumentException.class);
    assertThat(code(() -> JourNonTravaille.declarer(MERCREDI, ""))).isEqualTo("MOTIF_REQUIS");
  }
}
