package sn.ecole.viescolaire.infrastructure;

import java.util.UUID;
import org.springframework.data.repository.Repository;
import sn.ecole.viescolaire.domain.CorrectionTardive;
import sn.ecole.viescolaire.domain.CorrectionTardiveRepository;

/** Implémentation Spring Data du port {@link CorrectionTardiveRepository}. */
interface CorrectionTardiveJpaRepository
    extends Repository<CorrectionTardive, UUID>, CorrectionTardiveRepository {}
