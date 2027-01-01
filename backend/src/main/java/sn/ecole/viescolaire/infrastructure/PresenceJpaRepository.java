package sn.ecole.viescolaire.infrastructure;

import java.util.UUID;
import org.springframework.data.repository.Repository;
import sn.ecole.viescolaire.domain.Presence;
import sn.ecole.viescolaire.domain.PresenceRepository;

/** Implémentation Spring Data du port {@link PresenceRepository}. */
interface PresenceJpaRepository extends Repository<Presence, UUID>, PresenceRepository {}
