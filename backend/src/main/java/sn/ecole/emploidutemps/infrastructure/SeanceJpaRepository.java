package sn.ecole.emploidutemps.infrastructure;

import java.util.UUID;
import org.springframework.data.repository.Repository;
import sn.ecole.emploidutemps.domain.Seance;
import sn.ecole.emploidutemps.domain.SeanceRepository;

/** Implémentation Spring Data du port {@link SeanceRepository}. */
interface SeanceJpaRepository extends Repository<Seance, UUID>, SeanceRepository {}
