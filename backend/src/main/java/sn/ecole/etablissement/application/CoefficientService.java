package sn.ecole.etablissement.application;

import java.math.BigDecimal;
import java.time.Clock;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.ecole.etablissement.CodeCycle;
import sn.ecole.etablissement.ModeNotation;
import sn.ecole.etablissement.domain.Coefficient;
import sn.ecole.etablissement.domain.CoefficientRepository;
import sn.ecole.etablissement.domain.Cycle;
import sn.ecole.etablissement.domain.CycleRepository;
import sn.ecole.etablissement.domain.GrilleCoefficients;
import sn.ecole.etablissement.domain.GrilleCoefficientsRepository;
import sn.ecole.etablissement.domain.Matiere;
import sn.ecole.etablissement.domain.MatiereRepository;
import sn.ecole.etablissement.domain.Niveau;
import sn.ecole.etablissement.domain.NiveauRepository;
import sn.ecole.etablissement.domain.NiveauSerie;
import sn.ecole.etablissement.domain.NiveauSerieRepository;
import sn.ecole.etablissement.domain.Serie;
import sn.ecole.etablissement.domain.SerieRepository;
import sn.ecole.shared.application.JournalAudit;
import sn.ecole.shared.domain.ErreurMetier;

/**
 * Coefficients (moyen, secondaire) et barèmes (élémentaire) de chaque niveau, et de chaque série
 * quand le niveau en a. Aucune valeur par défaut : elles décident des moyennes, l'école les saisit.
 * Une grille s'enregistre en entier ; chaque changement est journalisé, avant et après.
 */
@Service
@Transactional
public class CoefficientService {

  /** Version rendue tant que rien n'est saisi. */
  static final int SANS_GRILLE = -1;

  /**
   * @param valeur null : matière pas notée à ce niveau
   */
  public record Ligne(Matiere matiere, BigDecimal valeur) {}

  /**
   * @param serie null pour un niveau sans série
   * @param total somme des valeurs, toujours calculée
   */
  public record Grille(
      Niveau niveau,
      Serie serie,
      CodeCycle codeCycle,
      ModeNotation mode,
      int version,
      List<Ligne> lignes,
      BigDecimal total) {}

  private final GrilleCoefficientsRepository grilles;
  private final CoefficientRepository coefficients;
  private final CycleRepository cycles;
  private final NiveauRepository niveaux;
  private final SerieRepository series;
  private final NiveauSerieRepository niveauxSeries;
  private final MatiereRepository matieres;
  private final JournalAudit journal;
  private final Clock horloge;

  public CoefficientService(
      GrilleCoefficientsRepository grilles,
      CoefficientRepository coefficients,
      CycleRepository cycles,
      NiveauRepository niveaux,
      SerieRepository series,
      NiveauSerieRepository niveauxSeries,
      MatiereRepository matieres,
      JournalAudit journal,
      Clock horloge) {
    this.grilles = grilles;
    this.coefficients = coefficients;
    this.cycles = cycles;
    this.niveaux = niveaux;
    this.series = series;
    this.niveauxSeries = niveauxSeries;
    this.matieres = matieres;
    this.journal = journal;
    this.horloge = horloge;
  }

  /** Une grille par niveau actif, ou par série du niveau, saisie ou non, dans l'ordre. */
  @PreAuthorize(Droits.LECTURE_PERSONNEL)
  @Transactional(readOnly = true)
  public List<Grille> lister() {
    Map<UUID, Cycle> parCycle = new HashMap<>();
    cycles.findAll().forEach(c -> parCycle.put(c.getId(), c));
    Map<UUID, Set<UUID>> seriesParNiveau = new HashMap<>();
    for (NiveauSerie ns : niveauxSeries.findAll()) {
      seriesParNiveau.computeIfAbsent(ns.getNiveauId(), x -> new HashSet<>()).add(ns.getSerieId());
    }
    List<Serie> toutesSeries = series.findAllByOrderByCode();
    List<Matiere> toutesMatieres = matieres.findAllByOrderByOrdreAscLibelleAsc();
    List<GrilleCoefficients> saisies = grilles.findAll();
    Map<UUID, Map<UUID, BigDecimal>> valeurs = new HashMap<>();
    for (Coefficient c : coefficients.findAll()) {
      valeurs
          .computeIfAbsent(c.getGrilleId(), x -> new HashMap<>())
          .put(c.getMatiereId(), c.getValeur());
    }
    List<Grille> resultat = new ArrayList<>();
    for (Niveau n : niveaux.findAllByOrderByOrdre()) {
      if (!n.isActif()) {
        continue;
      }
      Cycle cycle = parCycle.get(n.getCycleId());
      for (Serie s : seriesDe(n, seriesParNiveau, toutesSeries)) {
        GrilleCoefficients g = trouver(saisies, n.getId(), s, cycle.getModeNotation());
        resultat.add(
            vue(
                n,
                s,
                cycle,
                g,
                toutesMatieres,
                g == null ? Map.of() : valeurs.getOrDefault(g.getId(), Map.of())));
      }
    }
    return resultat;
  }

  /**
   * Remplace la grille d'un niveau (et d'une série).
   *
   * @param serieId obligatoire si le niveau a des séries, null sinon
   * @param version version lue, -1 si rien n'était saisi
   * @param saisie valeur par matière ; une matière absente n'est pas notée
   */
  @PreAuthorize(Droits.NOTATION)
  public Grille definir(UUID niveauId, UUID serieId, int version, Map<UUID, BigDecimal> saisie) {
    Niveau niveau =
        niveaux
            .findById(niveauId)
            .orElseThrow(() -> Erreurs.introuvable("NIVEAU_INTROUVABLE", "Niveau introuvable."));
    Cycle cycle = cycles.findById(niveau.getCycleId()).orElseThrow();
    Serie serie = serie(niveau, serieId);
    List<Matiere> toutes = matieres.findAllByOrderByOrdreAscLibelleAsc();
    verifier(saisie, toutes, cycle);

    GrilleCoefficients grille =
        trouver(grilles.findAll(), niveauId, serie, cycle.getModeNotation());
    if (version != version(grille)) {
      throw conflit();
    }
    if (grille == null) {
      grille = GrilleCoefficients.creer(niveauId, serieId, cycle.getModeNotation());
    }
    List<Coefficient> existants =
        grille.getVersion() == null ? List.of() : coefficients.findByGrilleId(grille.getId());
    Map<String, String> avant = resume(valeurs(existants), toutes);
    Map<String, String> apres = resume(saisie, toutes);
    if (!avant.equals(apres) || grille.getVersion() == null) {
      grille.noterModification();
      grille = enregistrer(grille);
      appliquer(grille, existants, saisie);
      journal.consigner(
          "COEFFICIENTS_MODIFIES",
          "Niveau",
          niveauId,
          Map.of(
              "serie",
              serie == null ? "" : serie.getCode(),
              "mode",
              grille.getMode().name(),
              "avant",
              avant,
              "apres",
              apres));
    }
    return vue(niveau, serie, cycle, grille, toutes, saisie);
  }

  // ---

  /** Séries actives du niveau ; une liste d'un seul null s'il n'en a pas. */
  private static List<Serie> seriesDe(
      Niveau n, Map<UUID, Set<UUID>> seriesParNiveau, List<Serie> toutes) {
    Set<UUID> ids = seriesParNiveau.getOrDefault(n.getId(), Set.of());
    List<Serie> siennes = new ArrayList<>();
    if (ids.isEmpty()) {
      siennes.add(null);
    } else {
      toutes.stream().filter(s -> s.isActif() && ids.contains(s.getId())).forEach(siennes::add);
    }
    return siennes;
  }

  private Serie serie(Niveau niveau, UUID serieId) {
    List<UUID> proposees =
        niveauxSeries.findByNiveauId(niveau.getId()).stream().map(NiveauSerie::getSerieId).toList();
    if (serieId == null) {
      if (!proposees.isEmpty()) {
        throw Erreurs.invalide(
            "SERIE_REQUISE", "Ce niveau a des séries : indiquez celle des coefficients.");
      }
      return null;
    }
    if (!proposees.contains(serieId)) {
      throw Erreurs.invalide("SERIE_INVALIDE", "Cette série n'est pas proposée à ce niveau.");
    }
    return series
        .findById(serieId)
        .orElseThrow(() -> Erreurs.introuvable("SERIE_INTROUVABLE", "Série introuvable."));
  }

  private static void verifier(Map<UUID, BigDecimal> saisie, List<Matiere> toutes, Cycle cycle) {
    Set<UUID> duCycle = new HashSet<>();
    toutes.stream()
        .filter(m -> m.getCycles().contains(cycle.getCode()))
        .forEach(m -> duCycle.add(m.getId()));
    for (Map.Entry<UUID, BigDecimal> e : saisie.entrySet()) {
      if (!duCycle.contains(e.getKey())) {
        throw Erreurs.invalide(
            "MATIERE_HORS_CYCLE", "Une des matières n'est pas enseignée dans ce cycle.");
      }
      Coefficient.valider(e.getValue(), cycle.getModeNotation());
    }
  }

  private void appliquer(
      GrilleCoefficients grille, List<Coefficient> existants, Map<UUID, BigDecimal> saisie) {
    Set<UUID> connues = new HashSet<>();
    for (Coefficient c : existants) {
      connues.add(c.getMatiereId());
      BigDecimal nouvelle = saisie.get(c.getMatiereId());
      if (nouvelle == null) {
        c.supprimer(horloge.instant());
        coefficients.save(c);
      } else if (c.changer(nouvelle)) {
        coefficients.save(c);
      }
    }
    for (Map.Entry<UUID, BigDecimal> e : saisie.entrySet()) {
      if (!connues.contains(e.getKey())) {
        coefficients.save(Coefficient.creer(grille.getId(), e.getKey(), e.getValue()));
      }
    }
  }

  /** Deux premières saisies simultanées : l'index unique refuse la seconde. */
  private GrilleCoefficients enregistrer(GrilleCoefficients grille) {
    try {
      return grilles.saveAndFlush(grille);
    } catch (DataIntegrityViolationException e) {
      throw conflit();
    }
  }

  private static ErreurMetier conflit() {
    return Erreurs.conflit(
        "CONFLIT_VERSION", "La donnée a été modifiée entre-temps : rechargez-la puis recommencez.");
  }

  private static int version(GrilleCoefficients g) {
    return g == null ? SANS_GRILLE : g.getVersion();
  }

  private static GrilleCoefficients trouver(
      List<GrilleCoefficients> grilles, UUID niveauId, Serie serie, ModeNotation mode) {
    UUID serieId = serie == null ? null : serie.getId();
    return grilles.stream()
        .filter(g -> g.getNiveauId().equals(niveauId))
        .filter(g -> Objects.equals(g.getSerieId(), serieId))
        .filter(g -> g.getMode() == mode)
        .findFirst()
        .orElse(null);
  }

  private static Map<UUID, BigDecimal> valeurs(List<Coefficient> lignes) {
    Map<UUID, BigDecimal> valeurs = new HashMap<>();
    lignes.forEach(c -> valeurs.put(c.getMatiereId(), c.getValeur()));
    return valeurs;
  }

  /** Code de la matière et valeur, pour comparer et journaliser. */
  private static Map<String, String> resume(Map<UUID, BigDecimal> valeurs, List<Matiere> toutes) {
    Map<String, String> resume = new TreeMap<>();
    for (Matiere m : toutes) {
      BigDecimal v = valeurs.get(m.getId());
      if (v != null) {
        resume.put(m.getCode(), v.stripTrailingZeros().toPlainString());
      }
    }
    return resume;
  }

  /** Matières du cycle : actives, ou déjà notées à ce niveau. */
  private static Grille vue(
      Niveau niveau,
      Serie serie,
      Cycle cycle,
      GrilleCoefficients grille,
      List<Matiere> toutes,
      Map<UUID, BigDecimal> valeurs) {
    List<Ligne> lignes =
        toutes.stream()
            .filter(m -> m.getCycles().contains(cycle.getCode()))
            .filter(m -> m.isActif() || valeurs.containsKey(m.getId()))
            .sorted(Comparator.comparingInt(Matiere::getOrdre))
            .map(m -> new Ligne(m, valeurs.get(m.getId())))
            .toList();
    BigDecimal total =
        lignes.stream()
            .map(Ligne::valeur)
            .filter(Objects::nonNull)
            .reduce(BigDecimal.ZERO, BigDecimal::add);
    return new Grille(
        niveau, serie, cycle.getCode(), cycle.getModeNotation(), version(grille), lignes, total);
  }
}
