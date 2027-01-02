package sn.ecole.communication.infrastructure;

import java.util.UUID;
import org.springframework.data.repository.Repository;
import sn.ecole.communication.domain.Notification;
import sn.ecole.communication.domain.NotificationRepository;

/** Implémentation Spring Data du port {@link NotificationRepository}. */
interface NotificationJpaRepository
    extends Repository<Notification, UUID>, NotificationRepository {}
