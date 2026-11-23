package sn.ecole.emploidutemps.domain;

import java.util.List;
import java.util.UUID;

/** Port de persistance : toujours limité à l'école courante (filtre Hibernate + RLS). */
public interface SemaineTypeRepository {

  List<SemaineType> findByClasseIdOrderByValableDuAsc(UUID classeId);

  List<SemaineType> findByAnneeId(UUID anneeId);

  boolean existsByClasseId(UUID classeId);

  SemaineType save(SemaineType semaine);

  SemaineType saveAndFlush(SemaineType semaine);
}
