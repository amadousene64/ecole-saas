package sn.ecole.emploidutemps.infrastructure;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;
import sn.ecole.emploidutemps.domain.Seance;
import sn.ecole.emploidutemps.domain.SeanceRepository;

/** Implémentation Spring Data du port {@link SeanceRepository}. */
interface SeanceJpaRepository extends Repository<Seance, UUID>, SeanceRepository {

  @Override
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select s from Seance s where s.id = :id")
  Optional<Seance> verrouiller(@Param("id") UUID id);
}
