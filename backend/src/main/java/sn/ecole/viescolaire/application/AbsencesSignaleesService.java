package sn.ecole.viescolaire.application;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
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
    Appel appel = tenu(appelId);
    if (appel == null) {
      return List.of();
    }
    return presences
        .findByAppelIdInAndStatutIn(Set.of(appelId), Set.of(StatutPresence.ABSENT))
        .stream()
        .map(p -> absence(appel, p))
        .toList();
  }

  @Override
  public List<Retour> revenus(UUID appelId) {
    Appel appel = tenu(appelId);
    if (appel == null) {
      return List.of();
    }
    List<Presence> vus =
        presences.findByAppelIdInAndStatutIn(
            Set.of(appelId),
            Set.of(StatutPresence.PRESENT, StatutPresence.RETARD, StatutPresence.HORS_GROUPE));
    if (vus.isEmpty()) {
      return List.of();
    }
    Set<UUID> absents = absentsDuJour(vus, appel.getDate());
    return vus.stream()
        .filter(p -> !absents.contains(p.getInscriptionId()))
        .map(p -> retour(appel, p))
        .toList();
  }

  /** Parmi ces élèves, ceux qui manquent à une autre séance tenue ce jour-là. */
  private Set<UUID> absentsDuJour(List<Presence> vus, LocalDate jour) {
    List<Presence> absences =
        presences
            .desJours(vus.stream().map(Presence::getInscriptionId).toList(), Set.of(jour))
            .stream()
            .filter(p -> p.getStatut() == StatutPresence.ABSENT)
            .toList();
    Set<UUID> tenus =
        appels
            .findByIdIn(absences.stream().map(Presence::getAppelId).collect(Collectors.toSet()))
            .stream()
            .filter(a -> seances.estTenue(a.getSeanceId()))
            .map(Appel::getId)
            .collect(Collectors.toSet());
    return absences.stream()
        .filter(p -> tenus.contains(p.getAppelId()))
        .map(Presence::getInscriptionId)
        .collect(Collectors.toSet());
  }

  /** L'appel, si sa séance n'a pas été annulée ; sinon null. */
  private Appel tenu(UUID appelId) {
    return appels.findByIdIn(Set.of(appelId)).stream()
        .filter(a -> seances.estTenue(a.getSeanceId()))
        .findFirst()
        .orElse(null);
  }

  private static Retour retour(Appel appel, Presence p) {
    return new Retour(
        p.getInscriptionId(),
        appel.getDate(),
        appel.getDebut(),
        p.getHeureArrivee(),
        p.getStatut() == StatutPresence.HORS_GROUPE);
  }

  private static Absence absence(Appel appel, Presence p) {
    return new Absence(p.getInscriptionId(), appel.getDate(), appel.getDebut(), p.getModifieLe());
  }
}
