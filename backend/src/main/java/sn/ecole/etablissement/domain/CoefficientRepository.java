package sn.ecole.etablissement.domain;

import java.util.List;
import java.util.UUID;

/** Port de persistance : toujours limité à l'école courante (filtre Hibernate + RLS). */
public interface CoefficientRepository {

  List<Coefficient> findAll();

  List<Coefficient> findByGrilleId(UUID grilleId);

  Coefficient save(Coefficient coefficient);
}
