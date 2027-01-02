package sn.ecole.communication.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class NotificationTest {

  private static final Instant MAINTENANT = Instant.parse("2026-11-04T08:40:00Z");

  private static Notification preparee() {
    return Notification.absence(
        UUID.randomUUID(),
        UUID.randomUUID(),
        UUID.randomUUID(),
        LocalDate.of(2026, 11, 4),
        0,
        "École : Awa est notée absente ce matin, à 8h.");
  }

  @Test
  void lEnvoiNeGardeQueLaFinDuNumero() {
    Notification n = preparee();
    n.envoyee(MAINTENANT, "+221771234501", "ref", true);
    assertThat(n.getStatut()).isEqualTo(StatutNotification.ENVOYEE);
    assertThat(n.getFinTelephone()).isEqualTo("01");
  }

  @Test
  void unEtatFinalNeChangePlus() {
    Notification n = preparee();
    n.echec();
    assertThat(n.getStatut()).isEqualTo(StatutNotification.ECHEC);
    assertThatThrownBy(n::annuler).isInstanceOf(IllegalStateException.class);
  }
}
