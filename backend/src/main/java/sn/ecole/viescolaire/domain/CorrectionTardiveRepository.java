package sn.ecole.viescolaire.domain;

import java.util.List;
import java.util.UUID;

/** Port de persistance : toujours limité à l'école courante (filtre Hibernate + RLS). */
public interface CorrectionTardiveRepository {

  List<CorrectionTardive> findByAppelIdOrderByFaiteLe(UUID appelId);

  CorrectionTardive save(CorrectionTardive correction);
}
