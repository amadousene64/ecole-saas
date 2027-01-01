package sn.ecole.emploidutemps.infrastructure;

import java.util.UUID;
import org.springframework.data.repository.Repository;
import sn.ecole.emploidutemps.domain.JourNonTravaille;
import sn.ecole.emploidutemps.domain.JourNonTravailleRepository;

/** Implémentation Spring Data du port {@link JourNonTravailleRepository}. */
interface JourNonTravailleJpaRepository
    extends Repository<JourNonTravaille, UUID>, JourNonTravailleRepository {}
