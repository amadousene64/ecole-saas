package sn.ecole.emploidutemps.domain;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Port de persistance : toujours limité à l'école courante (filtre Hibernate + RLS). */
public interface SeanceRepository {

  Optional<Seance> findById(UUID id);

  List<Seance> findByIdIn(Collection<UUID> ids);

  /** Verrou de ligne jusqu'à la fin de la transaction (appel, annulation). */
  Optional<Seance> verrouiller(UUID id);

  List<Seance> findByDateOrderByDebutAsc(LocalDate date);

  List<Seance> findByClasseIdAndDateGreaterThanEqual(UUID classeId, LocalDate date);

  boolean existsByMatiereId(UUID matiereId);

  boolean existsByCreneauId(UUID creneauId);

  boolean existsByClasseId(UUID classeId);

  Seance save(Seance seance);
}
