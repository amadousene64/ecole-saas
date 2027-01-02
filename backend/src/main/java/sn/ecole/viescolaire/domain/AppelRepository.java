package sn.ecole.viescolaire.domain;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Port de persistance : toujours limité à l'école courante (filtre Hibernate + RLS). */
public interface AppelRepository {

  Optional<Appel> findBySeanceId(UUID seanceId);

  List<Appel> findBySeanceIdIn(Collection<UUID> seanceIds);

  List<Appel> findByIdIn(Collection<UUID> ids);

  List<Appel> findByClasseIdInAndDateIn(Collection<UUID> classeIds, Collection<LocalDate> dates);

  /** Dernier appel du même cours en demi-groupe : il dit qui n'est pas dans ce groupe. */
  Optional<Appel> findFirstByClasseIdAndMatiereIdAndGroupeOrderByDateDescDebutDesc(
      UUID classeId, UUID matiereId, String groupe);

  Appel save(Appel appel);
}
