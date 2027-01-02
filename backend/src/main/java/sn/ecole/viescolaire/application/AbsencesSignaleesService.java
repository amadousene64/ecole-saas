package sn.ecole.viescolaire.application;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.ecole.emploidutemps.SeancesScolaires;
import sn.ecole.viescolaire.AbsencesSignalees;
import sn.ecole.viescolaire.domain.Appel;
import sn.ecole.viescolaire.domain.AppelRepository;
import sn.ecole.viescolaire.domain.Presence;
import sn.ecole.viescolaire.domain.PresenceRepository;
import sn.ecole.viescolaire.domain.StatutPresence;

/** Implémentation de {@link AbsencesSignalees}. */
@Service
@Transactional(readOnly = true)
public class AbsencesSignaleesService implements AbsencesSignalees {

  private final AppelRepository appels;
  private final PresenceRepository presences;
  private final SeancesScolaires seances;

  public AbsencesSignaleesService(
      AppelRepository appels, PresenceRepository presences, SeancesScolaires seances) {
    this.appels = appels;
    this.presences = presences;
    this.seances = seances;
  }

  @Override
  public List<Absence> deLAppel(UUID appelId) {
    Appel appel = appels.findByIdIn(Set.of(appelId)).stream().findFirst().orElse(null);
    if (appel == null || !seances.estTenue(appel.getSeanceId())) {
      return List.of();
    }
    return presences
        .findByAppelIdInAndStatutIn(Set.of(appelId), Set.of(StatutPresence.ABSENT))
        .stream()
        .map(p -> absence(appel, p))
        .toList();
  }

  private static Absence absence(Appel appel, Presence p) {
    return new Absence(p.getInscriptionId(), appel.getDate(), appel.getDebut(), p.getModifieLe());
  }
}
