package sn.ecole.communication.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import sn.ecole.shared.domain.ErreurMetier;

class ReglageNotificationsTest {

  @Test
  void desactiveAuDepart() {
    assertThat(new ReglageNotifications().isActif()).isFalse();
  }

  @Test
  void alerteA80PourCentEtArretA100() {
    ReglageNotifications r = new ReglageNotifications();
    r.regler(true, 50);
    assertThat(r.niveau(39)).isEqualTo(NiveauPlafond.NORMAL);
    assertThat(r.niveau(40)).isEqualTo(NiveauPlafond.PROCHE);
    assertThat(r.niveau(49)).isEqualTo(NiveauPlafond.PROCHE);
    assertThat(r.niveau(50)).isEqualTo(NiveauPlafond.ATTEINT);
  }

  @Test
  void lePlafondEstBorne() {
    ReglageNotifications r = new ReglageNotifications();
    assertThatThrownBy(() -> r.regler(true, 0)).isInstanceOf(ErreurMetier.class);
    assertThatThrownBy(() -> r.regler(true, 100_001)).isInstanceOf(ErreurMetier.class);
  }
}
