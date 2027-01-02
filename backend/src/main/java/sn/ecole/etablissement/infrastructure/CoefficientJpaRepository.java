package sn.ecole.etablissement.infrastructure;

import java.util.UUID;
import org.springframework.data.repository.Repository;
import sn.ecole.etablissement.domain.Coefficient;
import sn.ecole.etablissement.domain.CoefficientRepository;

/** Implémentation Spring Data du port {@link CoefficientRepository}. */
interface CoefficientJpaRepository extends Repository<Coefficient, UUID>, CoefficientRepository {}
