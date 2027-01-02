package sn.ecole.emploidutemps.application;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.ecole.emploidutemps.SeancesScolaires;
import sn.ecole.emploidutemps.application.SeanceService.VueSeance;
import sn.ecole.emploidutemps.domain.Seance;
import sn.ecole.emploidutemps.domain.SeanceRepository;

/** Séances lues par l'appel (module vie scolaire), qui contrôle qui peut le faire. */
@Service
@Transactional
public class SeancesScolairesService implements SeancesScolaires {

  private final SeanceRepository seances;
  private final SeanceService service;

  public SeancesScolairesService(SeanceRepository seances, SeanceService service) {
    this.seances = seances;
    this.service = service;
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
