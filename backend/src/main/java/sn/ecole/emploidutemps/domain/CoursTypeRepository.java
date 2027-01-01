package sn.ecole.emploidutemps.domain;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

/** Port de persistance : toujours limité à l'école courante (filtre Hibernate + RLS). */
public interface CoursTypeRepository {

  List<CoursType> findBySemaineTypeIdIn(Collection<UUID> semaineTypeIds);

  boolean existsByMatiereId(UUID matiereId);

  boolean existsByCreneauId(UUID creneauId);

  CoursType save(CoursType cours);
}
