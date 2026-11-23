package sn.ecole.emploidutemps.infrastructure;

import java.util.UUID;
import org.springframework.data.repository.Repository;
import sn.ecole.emploidutemps.domain.CoursType;
import sn.ecole.emploidutemps.domain.CoursTypeRepository;

/** Implémentation Spring Data du port {@link CoursTypeRepository}. */
interface CoursTypeJpaRepository extends Repository<CoursType, UUID>, CoursTypeRepository {}
