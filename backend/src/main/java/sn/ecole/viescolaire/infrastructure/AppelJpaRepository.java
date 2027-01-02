package sn.ecole.viescolaire.infrastructure;

import java.util.UUID;
import org.springframework.data.repository.Repository;
import sn.ecole.viescolaire.domain.Appel;
import sn.ecole.viescolaire.domain.AppelRepository;

/** Implémentation Spring Data du port {@link AppelRepository}. */
interface AppelJpaRepository extends Repository<Appel, UUID>, AppelRepository {}
