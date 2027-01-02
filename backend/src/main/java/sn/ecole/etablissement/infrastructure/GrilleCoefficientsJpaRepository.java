package sn.ecole.etablissement.infrastructure;

import java.util.UUID;
import org.springframework.data.repository.Repository;
import sn.ecole.etablissement.domain.GrilleCoefficients;
import sn.ecole.etablissement.domain.GrilleCoefficientsRepository;

/** Implémentation Spring Data du port {@link GrilleCoefficientsRepository}. */
interface GrilleCoefficientsJpaRepository
    extends Repository<GrilleCoefficients, UUID>, GrilleCoefficientsRepository {}
