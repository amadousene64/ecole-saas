package sn.ecole.communication.domain;

import java.util.Optional;

/** Port de persistance : toujours limité à l'école courante (filtre Hibernate + RLS). */
public interface ReglageNotificationsRepository {

  Optional<ReglageNotifications> findFirstBy();

  /** Verrou de ligne : deux envois simultanés ne dépassent pas ensemble le plafond. */
  Optional<ReglageNotifications> verrouiller();

  ReglageNotifications saveAndFlush(ReglageNotifications reglage);
}
