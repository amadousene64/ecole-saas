package sn.ecole.communication.domain;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Port de persistance : toujours limité à l'école courante (filtre Hibernate + RLS). */
public interface NotificationRepository {

  Optional<Notification> findById(UUID id);

  List<Notification> findByDateOrderByCreeLeDesc(LocalDate date);

  /** Messages de ce type déjà préparés pour ce rang de la journée, hors ces statuts. */
  boolean existsByTypeAndInscriptionIdAndResponsableIdAndDateAndRangAndStatutNotIn(
      TypeNotification type,
      UUID inscriptionId,
      UUID responsableId,
      LocalDate date,
      int rang,
      Collection<StatutNotification> statuts);

  int countByTypeAndInscriptionIdAndResponsableIdAndDateAndStatut(
      TypeNotification type,
      UUID inscriptionId,
      UUID responsableId,
      LocalDate date,
      StatutNotification statut);

  List<Notification> findByTypeAndStatutAndDateAndInscriptionIdIn(
      TypeNotification type,
      StatutNotification statut,
      LocalDate date,
      Collection<UUID> inscriptionIds);

  /** SMS partis entre ces deux jours inclus, réels ou simulés. */
  long countByStatutAndSimuleeAndDateBetween(
      StatutNotification statut, boolean simulee, LocalDate debut, LocalDate fin);

  Notification save(Notification notification);
}
