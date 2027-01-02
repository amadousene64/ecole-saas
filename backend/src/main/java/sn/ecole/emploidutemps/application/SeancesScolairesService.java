package sn.ecole.emploidutemps.application;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.ecole.emploidutemps.SeancesScolaires;
import sn.ecole.emploidutemps.application.SeanceService.VueSeance;
import sn.ecole.emploidutemps.domain.DemiJournee;
import sn.ecole.emploidutemps.domain.Seance;
import sn.ecole.emploidutemps.domain.SeanceRepository;
import sn.ecole.etablissement.CodeCycle;
import sn.ecole.etablissement.ReferentielScolaire;
import sn.ecole.etablissement.ReferentielScolaire.AnneeEtCycle;

/** Séances lues par l'appel (module vie scolaire), qui contrôle qui peut le faire. */
@Service
@Transactional
public class SeancesScolairesService implements SeancesScolaires {

  private final SeanceRepository seances;
  private final SeanceService service;
  private final ReferentielScolaire referentiel;

  public SeancesScolairesService(
      SeanceRepository seances, SeanceService service, ReferentielScolaire referentiel) {
    this.seances = seances;
    this.service = service;
    this.referentiel = referentiel;
  }

  @Override
  @PreAuthorize(Droits.APPEL)
  @Transactional(readOnly = true)
  public Optional<SeanceScolaire> seance(UUID id) {
    return seances.findById(id).map(service::pourAppel).map(SeancesScolairesService::versPublic);
  }

  @Override
  @PreAuthorize(Droits.APPEL)
  public Optional<SeanceScolaire> verrouiller(UUID id) {
    return seances.verrouiller(id).map(service::pourAppel).map(SeancesScolairesService::versPublic);
  }

  @Override
  @PreAuthorize(Droits.ENSEIGNANT)
  public List<SeanceScolaire> aMaCharge(LocalDate date) {
    return service.miennes(date).stream().map(SeancesScolairesService::versPublic).toList();
  }

  @Override
  @PreAuthorize(Droits.SUIVI)
  public List<SeanceScolaire> aSurveiller(LocalDate date) {
    return service.aSurveiller(date).stream().map(SeancesScolairesService::versPublic).toList();
  }

  @Override
  @PreAuthorize(Droits.SUIVI)
  @Transactional(readOnly = true)
  public boolean surveille(SeanceScolaire seance) {
    return service.surveille(seance.anneeId(), seance.codeCycle(), seance.date());
  }

  @Override
  @Transactional(readOnly = true)
  public boolean estTenue(UUID id) {
    return seances.findById(id).filter(Seance::estPrevue).isPresent();
  }

  @Override
  @PreAuthorize(Droits.ASSIDUITE)
  @Transactional(readOnly = true)
  public List<SeanceTenue> tenues(Collection<UUID> ids) {
    List<Seance> prevues =
        ids.isEmpty()
            ? List.of()
            : seances.findByIdIn(ids).stream().filter(Seance::estPrevue).toList();
    if (prevues.isEmpty()) {
      return List.of();
    }
    Map<UUID, String> matieres = new HashMap<>();
    referentiel.matieres().forEach(m -> matieres.put(m.id(), m.libelle()));
    Map<CodeCycle, LocalTime> separations = new EnumMap<>(CodeCycle.class);
    referentiel.cycles().forEach(c -> separations.put(c.code(), c.separation()));
    Map<UUID, AnneeEtCycle> classes =
        referentiel.anneesEtCyclesDesClasses(
            prevues.stream().map(Seance::getClasseId).distinct().toList());
    return prevues.stream()
        .sorted(Comparator.comparing(Seance::getDate).thenComparing(Seance::getDebut))
        .map(s -> tenue(s, matieres, separations.get(classes.get(s.getClasseId()).codeCycle())))
        .toList();
  }

  private static SeanceTenue tenue(Seance s, Map<UUID, String> matieres, LocalTime separation) {
    return new SeanceTenue(
        s.getId(),
        s.getDate(),
        s.getDebut(),
        s.getFin(),
        s.getMatiereId() == null ? null : matieres.get(s.getMatiereId()),
        s.getGroupe(),
        estLeMatin(s, separation));
  }

  private static boolean estLeMatin(Seance s, LocalTime separation) {
    return s.getDemiJournee() != null
        ? s.getDemiJournee() == DemiJournee.MATIN
        : s.getDebut().isBefore(separation);
  }

  private static SeanceScolaire versPublic(VueSeance vue) {
    Seance s = vue.seance();
    return new SeanceScolaire(
        s.getId(),
        s.getAnneeId(),
        s.getClasseId(),
        vue.classe(),
        vue.codeCycle(),
        s.getDate(),
        s.getDebut(),
        s.getFin(),
        s.getMatiereId(),
        vue.matiere(),
        vue.salle(),
        s.getGroupe(),
        s.estPrevue(),
        vue.enseignantId(),
        vue.enseignant(),
        s.getRemplacantId() != null);
  }
}
