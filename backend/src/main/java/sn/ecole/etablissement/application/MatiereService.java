package sn.ecole.etablissement.application;

import java.time.Clock;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.ecole.etablissement.CodeCycle;
import sn.ecole.etablissement.VerificateurUtilisationMatiere;
import sn.ecole.etablissement.domain.Matiere;
import sn.ecole.etablissement.domain.MatiereRepository;
import sn.ecole.etablissement.domain.ModeleSenegalais;
import sn.ecole.shared.application.JournalAudit;

/**
 * Matières de l'école, dans l'ordre d'affichage. Une matière qui ne sert plus se désactive ; la
 * suppression (logique) est refusée dès qu'une affectation ou un emploi du temps l'utilise. Tant
 * qu'elle a un coefficient, elle ne se supprime pas et ne quitte pas le cycle concerné : sinon les
 * moyennes changeraient sans le directeur ni le censeur. Chaque création, modification ou
 * suppression est tracée dans le journal d'audit.
 */
@Service
@Transactional
public class MatiereService {

  /** Saisie d'une matière. */
  public record Saisie(
      String code, String libelle, String groupe, Collection<CodeCycle> cycles, int ordre) {}

  private final MatiereRepository matieres;
  private final CoefficientService coefficients;
  private final JournalAudit journal;
  private final Clock horloge;

  /** Modules qui citent une matière (affectations, emploi du temps). */
  private final List<VerificateurUtilisationMatiere> verificateurs;

  public MatiereService(
      MatiereRepository matieres,
      CoefficientService coefficients,
      JournalAudit journal,
      Clock horloge,
      List<VerificateurUtilisationMatiere> verificateurs) {
    this.horloge = horloge;
    this.verificateurs = List.copyOf(verificateurs);
    this.matieres = matieres;
    this.coefficients = coefficients;
    this.journal = journal;
  }

  @PreAuthorize(Droits.LECTURE_PERSONNEL)
  @Transactional(readOnly = true)
  public List<Matiere> lister() {
    return matieres.findAllByOrderByOrdreAscLibelleAsc();
  }

  @PreAuthorize(Droits.PEDAGOGIE)
  public Matiere creer(Saisie s) {
    Matiere matiere = Matiere.creer(s.code(), s.libelle(), s.groupe(), s.cycles(), s.ordre());
    verifierCodeLibre(matiere.getCode(), null);
    Matiere creee = matieres.save(matiere);
    journal.consigner("MATIERE_CREEE", "Matiere", creee.getId(), resume(creee));
    return creee;
  }

  @PreAuthorize(Droits.PEDAGOGIE)
  public Matiere modifier(UUID id, int version, Saisie s, boolean actif) {
    Matiere matiere = charger(id);
    Erreurs.verifierVersion(version, matiere);
    // Avant de modifier l'entité : la requête de contrôle écrirait sinon la modification en base.
    verifierCodeLibre(s.code() == null ? "" : s.code().strip().toUpperCase(Locale.ROOT), id);
    Set<CodeCycle> quittes = EnumSet.noneOf(CodeCycle.class);
    quittes.addAll(matiere.getCycles());
    if (s.cycles() != null) {
      quittes.removeAll(s.cycles());
    }
    verifierSansCoefficient(id, quittes);
    Map<String, Object> avant = resume(matiere);
    matiere.modifier(s.code(), s.libelle(), s.groupe(), s.cycles(), s.ordre(), actif);
    Matiere modifiee = matieres.save(matiere);
    journal.consigner(
        "MATIERE_MODIFIEE",
        "Matiere",
        modifiee.getId(),
        Map.of("avant", avant, "apres", resume(modifiee)));
    return modifiee;
  }

  @PreAuthorize(Droits.PEDAGOGIE)
  public void supprimer(UUID id) {
    Matiere matiere = charger(id);
    if (verificateurs.stream().anyMatch(v -> v.matiereUtilisee(id))) {
      throw Erreurs.conflit(
          "MATIERE_UTILISEE",
          "Cette matière est utilisée (affectations ou emploi du temps) : désactivez-la plutôt.");
    }
    verifierSansCoefficient(id, EnumSet.allOf(CodeCycle.class));
    matiere.supprimer(horloge.instant());
    matieres.save(matiere);
    journal.consigner("MATIERE_SUPPRIMEE", "Matiere", id, resume(matiere));
  }

  /**
   * Ajoute les matières usuelles du modèle sénégalais dont le code manque encore ; n'en modifie
   * aucune. Renvoie celles ajoutées (aucune au second appel).
   */
  @PreAuthorize(Droits.PEDAGOGIE)
  public List<Matiere> ajouterModele() {
    List<Matiere> ajoutees = new ArrayList<>();
    for (ModeleSenegalais.ModeleMatiere m : ModeleSenegalais.MATIERES) {
      if (matieres.findByCode(m.code()).isEmpty()) {
        ajoutees.add(
            matieres.save(Matiere.creer(m.code(), m.libelle(), m.groupe(), m.cycles(), m.ordre())));
      }
    }
    ajoutees.forEach(m -> journal.consigner("MATIERE_CREEE", "Matiere", m.getId(), resume(m)));
    return ajoutees;
  }

  private static Map<String, Object> resume(Matiere m) {
    return Map.of(
        "code",
        m.getCode(),
        "libelle",
        m.getLibelle(),
        "cycles",
        m.getCycles(),
        "actif",
        m.isActif());
  }

  private Matiere charger(UUID id) {
    return matieres
        .findById(id)
        .orElseThrow(() -> Erreurs.introuvable("MATIERE_INTROUVABLE", "Matière introuvable."));
  }

  private void verifierSansCoefficient(UUID id, Set<CodeCycle> cycles) {
    if (cycles.isEmpty()) {
      return;
    }
    for (CoefficientService.Grille g : coefficients.lister()) {
      boolean notee =
          g.lignes().stream().anyMatch(l -> l.matiere().getId().equals(id) && l.valeur() != null);
      if (notee && cycles.contains(g.codeCycle())) {
        throw Erreurs.conflit(
            "MATIERE_NOTEE",
            "Cette matière a un coefficient ou un barème en "
                + g.niveau().getLibelle()
                + (g.serie() == null ? "" : " " + g.serie().getCode())
                + " : le directeur ou le censeur doit d'abord le retirer.");
      }
    }
  }

  private void verifierCodeLibre(String code, UUID sauf) {
    matieres
        .findByCode(code)
        .filter(autre -> !autre.getId().equals(sauf))
        .ifPresent(
            autre -> {
              throw Erreurs.conflit(
                  "MATIERE_EXISTANTE", "Une matière porte déjà le code " + code + ".");
            });
  }
}
