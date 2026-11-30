package sn.ecole.personnel.application;

import java.time.LocalDate;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.ecole.etablissement.VerificateurUtilisationMatiere;
import sn.ecole.personnel.AffectationsScolaires;
import sn.ecole.personnel.domain.Affectation;
import sn.ecole.personnel.domain.AffectationRepository;
import sn.ecole.personnel.domain.MembrePersonnel;
import sn.ecole.personnel.domain.MembrePersonnelRepository;
import sn.ecole.personnel.domain.TypeAffectation;

/**
 * Affectations lues par les autres modules (emploi du temps), et refus de supprimer une matière
 * qu'une affectation cite.
 */
@Service
@Transactional(readOnly = true)
public class AffectationsScolairesService
    implements AffectationsScolaires, VerificateurUtilisationMatiere {

  private final AffectationRepository affectations;
  private final MembrePersonnelRepository membres;

  public AffectationsScolairesService(
      AffectationRepository affectations, MembrePersonnelRepository membres) {
    this.affectations = affectations;
    this.membres = membres;
  }

  @Override
  @PreAuthorize(Droits.LECTURE_EQUIPE)
  public Enseignants enseignantsLe(LocalDate jour) {
    Map<ClasseMatiere, UUID> parMatiere = new HashMap<>();
    Map<UUID, UUID> titulaires = new HashMap<>();
    for (Affectation a : affectations.findEnseignementsEnCoursLe(jour)) {
      if (a.getType() == TypeAffectation.TITULAIRE) {
        titulaires.put(a.getClasseId(), a.getUtilisateurId());
      } else if (a.getType() == TypeAffectation.ENSEIGNEMENT) {
        parMatiere.put(new ClasseMatiere(a.getClasseId(), a.getMatiereId()), a.getUtilisateurId());
      }
    }
    return new Enseignants(parMatiere, titulaires);
  }

  @Override
  @PreAuthorize(Droits.LECTURE_EQUIPE)
  public Map<UUID, String> noms(Collection<UUID> utilisateurs) {
    Set<UUID> demandes = Set.copyOf(utilisateurs);
    Map<UUID, MembrePersonnel> parUtilisateur = new HashMap<>();
    if (!demandes.isEmpty()) {
      membres
          .findByUtilisateurIdIn(demandes)
          .forEach(m -> parUtilisateur.put(m.getUtilisateurId(), m));
    }
    Map<UUID, String> noms = new LinkedHashMap<>();
    for (UUID u : demandes) {
      MembrePersonnel m = parUtilisateur.get(u);
      noms.put(u, nomAffiche(u, m));
    }
    return noms;
  }

  @Override
  @PreAuthorize(Droits.LECTURE_EQUIPE)
  public Set<CycleSurveille> cyclesSurveilles(UUID utilisateur, LocalDate jour) {
    return affectations.findByUtilisateurId(utilisateur).stream()
        .filter(a -> a.getType() == TypeAffectation.SURVEILLANCE && a.estEnCoursLe(jour))
        .map(a -> new CycleSurveille(a.getAnneeId(), a.getCodeCycle()))
        .collect(java.util.stream.Collectors.toUnmodifiableSet());
  }

  /** Une matière qu'une affectation (en cours ou passée) cite ne se supprime plus. */
  @Override
  @PreAuthorize(Droits.LECTURE_EQUIPE)
  public boolean matiereUtilisee(UUID matiereId) {
    return affectations.existsByMatiereId(matiereId);
  }

  private static String nomAffiche(UUID utilisateur, MembrePersonnel m) {
    String prenoms = m == null ? null : m.getPrenoms();
    String nom = m == null ? null : m.getNom();
    if ((prenoms == null || prenoms.isBlank()) && (nom == null || nom.isBlank())) {
      String id = utilisateur.toString();
      return "Compte …" + id.substring(id.length() - 4);
    }
    return ((prenoms == null ? "" : prenoms)
            + " "
            + (nom == null ? "" : nom.toUpperCase(java.util.Locale.ROOT)))
        .strip();
  }
}
