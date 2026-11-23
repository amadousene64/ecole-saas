package sn.ecole.emploidutemps.domain;

import java.time.LocalDate;
import java.util.List;

/** Port de persistance : toujours limité à l'école courante (filtre Hibernate + RLS). */
public interface JourNonTravailleRepository {

  boolean existsByDate(LocalDate date);

  List<JourNonTravaille> findByDateBetweenOrderByDate(LocalDate debut, LocalDate fin);

  JourNonTravaille save(JourNonTravaille jour);
}
