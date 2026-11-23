package sn.ecole.emploidutemps.application;

import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.ecole.emploidutemps.domain.CoursTypeRepository;
import sn.ecole.emploidutemps.domain.SeanceRepository;
import sn.ecole.emploidutemps.domain.SemaineTypeRepository;
import sn.ecole.etablissement.VerificateurUtilisationClasse;
import sn.ecole.etablissement.VerificateurUtilisationCreneau;
import sn.ecole.etablissement.VerificateurUtilisationMatiere;

/**
 * Une matière, un créneau ou une classe cités par une version de semaine type ou par une séance,
 * quelle que soit l'année, ne se suppriment plus : la matière et le créneau se désactivent.
 */
@Service
@Transactional(readOnly = true)
public class UtilisationEmploiDuTemps
    implements VerificateurUtilisationMatiere,
        VerificateurUtilisationCreneau,
        VerificateurUtilisationClasse {

  private final SemaineTypeRepository semaines;
  private final CoursTypeRepository cours;
  private final SeanceRepository seances;

  public UtilisationEmploiDuTemps(
      SemaineTypeRepository semaines, CoursTypeRepository cours, SeanceRepository seances) {
    this.semaines = semaines;
    this.cours = cours;
    this.seances = seances;
  }

  @Override
  @PreAuthorize(Droits.UTILISATION)
  public boolean matiereUtilisee(UUID matiereId) {
    return cours.existsByMatiereId(matiereId) || seances.existsByMatiereId(matiereId);
  }

  @Override
  @PreAuthorize(Droits.UTILISATION)
  public boolean creneauUtilise(UUID creneauId) {
    return cours.existsByCreneauId(creneauId) || seances.existsByCreneauId(creneauId);
  }

  @Override
  @PreAuthorize(Droits.UTILISATION)
  public boolean classeUtilisee(UUID classeId) {
    return semaines.existsByClasseId(classeId) || seances.existsByClasseId(classeId);
  }

  /** L'emploi du temps ne dépend pas des options choisies par les élèves. */
  @Override
  @PreAuthorize(Droits.UTILISATION)
  public boolean optionUtilisee(UUID classeId, UUID optionId) {
    return false;
  }
}
