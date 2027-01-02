package sn.ecole.viescolaire.application;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.ecole.emploidutemps.SeancesScolaires;
import sn.ecole.etablissement.ReferentielScolaire;
import sn.ecole.etablissement.ReferentielScolaire.AnneeEnCours;
import sn.ecole.inscription.ElevesDeClasse;
import sn.ecole.shared.domain.ErreurMetier;
import sn.ecole.shared.domain.TypeErreur;
import sn.ecole.viescolaire.domain.Appel;
import sn.ecole.viescolaire.domain.AppelRepository;
import sn.ecole.viescolaire.domain.Assiduite;
import sn.ecole.viescolaire.domain.Assiduite.SeancePointee;
import sn.ecole.viescolaire.domain.Pointage;
import sn.ecole.viescolaire.domain.PresenceRepository;
import sn.ecole.viescolaire.domain.StatutPresence;

/**
 * Assiduité d'un élève pour l'année en cours, sur sa fiche. Rien n'est recopié : une séance
 * annulée, d'un jour non travaillé ou devenu chômé après l'appel ne compte plus dès sa lecture
 * suivante, et compte de nouveau si elle est rétablie.
 */
@Service
@Transactional(readOnly = true)
public class AssiduiteService {

  private static final Set<StatutPresence> SIGNALES =
      Set.of(StatutPresence.ABSENT, StatutPresence.RETARD);

  /** {@code annee} : libellé de l'année en cours. */
  public record VueAssiduite(String annee, Assiduite assiduite) {}

  private final AppelRepository appels;
  private final PresenceRepository presences;
  private final SeancesScolaires seances;
  private final ElevesDeClasse eleves;
  private final ReferentielScolaire referentiel;

  public AssiduiteService(
      AppelRepository appels,
      PresenceRepository presences,
      SeancesScolaires seances,
      ElevesDeClasse eleves,
      ReferentielScolaire referentiel) {
    this.appels = appels;
    this.presences = presences;
    this.seances = seances;
    this.eleves = eleves;
    this.referentiel = referentiel;
  }

  /** La direction et le censeur voient toute l'école ; l'élève d'une autre école est inconnu. */
  @PreAuthorize(Droits.ASSIDUITE)
  public VueAssiduite deLEleve(UUID eleveId) {
    AnneeEnCours annee =
        referentiel
            .anneeEnCours()
            .orElseThrow(() ->
                new ErreurMetier(
                    "AUCUNE_ANNEE_EN_COURS",
                    TypeErreur.CONFLIT,
                    "Aucune année scolaire n'est en cours."));
    List<UUID> inscriptions = eleves.inscriptionsDe(eleveId, annee.id());
    return new VueAssiduite(annee.libelle(), Assiduite.de(pointees(inscriptions)));
  }

  /**
   * L'élève à toutes les séances des journées où il est signalé : une demi-journée ne compte que
   * s'il n'a été vu à aucune autre séance.
   */
  private List<SeancePointee> pointees(List<UUID> inscriptions) {
    if (inscriptions.isEmpty()) {
      return List.of();
    }
    Set<UUID> signales =
        presences.findByInscriptionIdInAndStatutIn(inscriptions, SIGNALES).stream()
            .map(p -> p.getAppelId())
            .collect(Collectors.toSet());
    if (signales.isEmpty()) {
      return List.of();
    }
    List<Appel> concernes = appels.findByIdIn(signales);
    Map<UUID, UUID> seanceParAppel = new HashMap<>();
    appels
        .findByClasseIdInAndDateIn(
            concernes.stream().map(Appel::getClasseId).collect(Collectors.toSet()),
            concernes.stream().map(Appel::getDate).collect(Collectors.toSet()))
        .forEach(a -> seanceParAppel.put(a.getId(), a.getSeanceId()));
    Map<UUID, Pointage> parSeance = new HashMap<>();
    presences
        .findByAppelIdInAndInscriptionIdIn(seanceParAppel.keySet(), inscriptions)
        .forEach(p -> parSeance.put(seanceParAppel.get(p.getAppelId()), p.pointage()));
    return seances.tenues(parSeance.keySet()).stream()
        .map(s ->
            new SeancePointee(
                s.id(),
                s.date(),
                s.debut(),
                s.fin(),
                s.matin(),
                s.matiere(),
                s.groupe(),
                parSeance.get(s.id())))
        .toList();
  }
}
