package sn.ecole.emploidutemps.infrastructure;

import java.util.UUID;
import org.springframework.data.repository.Repository;
import sn.ecole.emploidutemps.domain.SemaineType;
import sn.ecole.emploidutemps.domain.SemaineTypeRepository;

/** Implémentation Spring Data du port {@link SemaineTypeRepository}. */
interface SemaineTypeJpaRepository extends Repository<SemaineType, UUID>, SemaineTypeRepository {}
