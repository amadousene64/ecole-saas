package sn.ecole.viescolaire.domain;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

/** Port de persistance : toujours limité à l'école courante (filtre Hibernate + RLS). */
public interface PresenceRepository {

  List<Presence> findByAppelId(UUID appelId);

  List<Presence> findByAppelIdInAndStatutIn(
      Collection<UUID> appelIds, Collection<StatutPresence> statuts);

  Presence save(Presence presence);
}
