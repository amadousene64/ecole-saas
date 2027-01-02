package sn.ecole.communication.infrastructure;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import sn.ecole.communication.domain.ReglageNotifications;
import sn.ecole.communication.domain.ReglageNotificationsRepository;

/** Implémentation Spring Data du port {@link ReglageNotificationsRepository}. */
interface ReglageNotificationsJpaRepository
    extends JpaRepository<ReglageNotifications, UUID>, ReglageNotificationsRepository {

  @Override
  ReglageNotifications saveAndFlush(ReglageNotifications reglage);

  @Override
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select r from ReglageNotifications r")
  Optional<ReglageNotifications> verrouiller();
}
