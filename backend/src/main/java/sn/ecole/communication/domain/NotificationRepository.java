package sn.ecole.communication.domain;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Port de persistance : toujours limité à l'école courante (filtre Hibernate + RLS). */
public interface NotificationRepository {

  Optional<Notification> findById(UUID id);

  List<Notification> findByDateOrderByCreeLeDesc(LocalDate date);

  boolean existsByInscriptionIdAndResponsableIdAndDate(
      UUID inscriptionId, UUID responsableId, LocalDate date);

  Notification save(Notification notification);
}
