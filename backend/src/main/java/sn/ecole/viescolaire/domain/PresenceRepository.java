package sn.ecole.viescolaire.domain;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

/** Port de persistance : toujours limité à l'école courante (filtre Hibernate + RLS). */
public interface PresenceRepository {

  List<Presence> findByAppelId(UUID appelId);

  List<Presence> findByAppelIdInAndStatutIn(
      Collection<UUID> appelIds, Collection<StatutPresence> statuts);

  List<Presence> findByInscriptionIdInAndStatutIn(
      Collection<UUID> inscriptionIds, Collection<StatutPresence> statuts);

  /** Présences de ces inscriptions ces jours-là, dans toutes les classes. */
  List<Presence> desJours(Collection<UUID> inscriptionIds, Collection<LocalDate> dates);

  Presence save(Presence presence);
}
