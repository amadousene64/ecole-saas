package sn.ecole.viescolaire.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalTime;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import sn.ecole.shared.domain.ErreurMetier;

class PresenceTest {

  private static final LocalTime HUIT = LocalTime.of(8, 0);
  private static final LocalTime DIX = LocalTime.of(10, 0);

  private static Pointage valider(StatutPresence statut, LocalTime heure, boolean demiGroupe) {
    return Pointage.valider(statut, heure, HUIT, DIX, demiGroupe);
  }

  private static void refuse(
      String code, StatutPresence statut, LocalTime heure, boolean demiGroupe) {
    assertThatThrownBy(() -> valider(statut, heure, demiGroupe))
        .isInstanceOfSatisfying(ErreurMetier.class, e -> assertThat(e.code()).isEqualTo(code));
  }

  @Test
  void unRetardPorteUneHeurePendantLaSeance() {
    assertThat(valider(StatutPresence.RETARD, HUIT, false).heureArrivee()).isEqualTo(HUIT);
    assertThat(valider(StatutPresence.RETARD, DIX, false).heureArrivee()).isEqualTo(DIX);
    refuse("HEURE_ARRIVEE_INVALIDE", StatutPresence.RETARD, null, false);
    refuse("HEURE_ARRIVEE_INVALIDE", StatutPresence.RETARD, HUIT.minusMinutes(1), false);
    refuse("HEURE_ARRIVEE_INVALIDE", StatutPresence.RETARD, DIX.plusMinutes(1), false);
  }

  @Test
  void lHeureEstIgnoreeSansRetard() {
    assertThat(valider(StatutPresence.ABSENT, HUIT, false))
        .isEqualTo(new Pointage(StatutPresence.ABSENT, null));
    assertThatIllegalArgumentException()
        .isThrownBy(() -> new Pointage(StatutPresence.PRESENT, HUIT));
  }

  @Test
  void horsDuGroupeNeVautQuEnDemiGroupe() {
    assertThat(valider(StatutPresence.HORS_GROUPE, null, true).statut())
        .isEqualTo(StatutPresence.HORS_GROUPE);
    refuse("STATUT_INVALIDE", StatutPresence.HORS_GROUPE, null, false);
    refuse("STATUT_REQUIS", null, null, false);
  }

  @Test
  void corrigerDitSiLaPresenceAChange() {
    Presence p = Presence.de(UUID.randomUUID(), UUID.randomUUID(), Pointage.PRESENT);
    assertThat(p.corriger(Pointage.PRESENT)).isFalse();
    assertThat(p.corriger(new Pointage(StatutPresence.RETARD, HUIT))).isTrue();
    assertThat(p.corriger(new Pointage(StatutPresence.RETARD, HUIT.plusMinutes(5)))).isTrue();
    assertThat(p.getHeureArrivee()).isEqualTo(HUIT.plusMinutes(5));
    assertThat(p.corriger(new Pointage(StatutPresence.ABSENT, null))).isTrue();
    assertThat(p.getHeureArrivee()).isNull();
  }
}
