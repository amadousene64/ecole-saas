package sn.ecole.viescolaire.infrastructure;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;
import sn.ecole.viescolaire.domain.Presence;
import sn.ecole.viescolaire.domain.PresenceRepository;

/** Implémentation Spring Data du port {@link PresenceRepository}. */
interface PresenceJpaRepository extends Repository<Presence, UUID>, PresenceRepository {

  @Override
  @Query(
      "select p from Presence p join Appel a on a.id = p.appelId"
          + " where p.inscriptionId in :inscriptions and a.date in :dates")
  List<Presence> desJours(
      @Param("inscriptions") Collection<UUID> inscriptionIds,
      @Param("dates") Collection<LocalDate> dates);
}
