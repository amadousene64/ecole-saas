package sn.ecole.communication.application;

import java.time.Clock;
import java.time.YearMonth;
import org.springframework.stereotype.Component;
import sn.ecole.communication.domain.NotificationRepository;
import sn.ecole.communication.domain.ReglageNotifications;
import sn.ecole.communication.domain.ReglageNotificationsRepository;
import sn.ecole.communication.domain.StatutNotification;

/** Réglage de l'école et SMS partis depuis le début du mois (réels ou simulés, jamais mêlés). */
@Component
class PlafondSms {

  private final ReglageNotificationsRepository reglages;
  private final NotificationRepository notifications;
  private final SmsGateway passerelle;
  private final Clock horloge;

  PlafondSms(
      ReglageNotificationsRepository reglages,
      NotificationRepository notifications,
      SmsGateway passerelle,
      Clock horloge) {
    this.reglages = reglages;
    this.notifications = notifications;
    this.passerelle = passerelle;
    this.horloge = horloge;
  }

  boolean actif() {
    return reglages.findFirstBy().map(ReglageNotifications::isActif).orElse(false);
  }

  /** Le réglage, verrouillé jusqu'à la fin de l'envoi en cours. */
  ReglageNotifications verrouiller() {
    return reglages.verrouiller().orElseGet(ReglageNotifications::new);
  }

  long consommes() {
    YearMonth mois = YearMonth.now(horloge);
    return notifications.countByStatutAndSimuleeAndDateBetween(
        StatutNotification.ENVOYEE, passerelle.simulation(), mois.atDay(1), mois.atEndOfMonth());
  }
}
