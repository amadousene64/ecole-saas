package sn.ecole.emploidutemps.application;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.ecole.emploidutemps.domain.CoursType;
import sn.ecole.emploidutemps.domain.CoursTypeRepository;
import sn.ecole.emploidutemps.domain.DemiJournee;
import sn.ecole.emploidutemps.domain.Journees;
import sn.ecole.emploidutemps.domain.Regles;
import sn.ecole.emploidutemps.domain.Seance;
import sn.ecole.emploidutemps.domain.SeanceRepository;
import sn.ecole.emploidutemps.domain.SemaineType;
import sn.ecole.emploidutemps.domain.SemaineTypeRepository;
import sn.ecole.etablissement.CodeCycle;
import sn.ecole.etablissement.ModeAppel;
import sn.ecole.etablissement.ReferentielScolaire;
import sn.ecole.etablissement.ReferentielScolaire.AnneeEnCours;
import sn.ecole.etablissement.ReferentielScolaire.AnneeEtCycle;
import sn.ecole.etablissement.ReferentielScolaire.AnneeScolaireInfo;
import sn.ecole.etablissement.ReferentielScolaire.ClasseScolaire;
import sn.ecole.etablissement.ReferentielScolaire.CreneauScolaire;
import sn.ecole.etablissement.ReferentielScolaire.CycleScolaire;
import sn.ecole.etablissement.ReferentielScolaire.MatiereScolaire;
import sn.ecole.etablissement.ReferentielScolaire.SalleScolaire;
import sn.ecole.personnel.AffectationsScolaires;
import sn.ecole.personnel.AffectationsScolaires.CycleSurveille;
import sn.ecole.personnel.AffectationsScolaires.Enseignants;
import sn.ecole.shared.application.JournalAudit;
import sn.ecole.shared.application.PerimetreScolaire;
import sn.ecole.shared.domain.RoleEcole;

/**
 * Semaine type de chaque classe, en versions datées. Une version publiée ne change plus : modifier
 * l'emploi du temps publie une nouvelle version, au plus tôt demain (la première d'une classe peut
 * valoir dès aujourd'hui). Les séances passées et du jour restent ; les journées futures déjà
 * générées sont réconciliées. Les conflits de classe (et de groupe), de salle et d'enseignant sont
 * refusés.
 */
@Service
@Transactional
public class EmploiDuTempsService {

  /** Cours saisi ; {@code salleId} et {@code groupe} facultatifs. */
  public record SaisieCours(
      DayOfWeek jour, UUID creneauId, UUID matiereId, UUID salleId, String groupe) {}

  public record VueCours(
      UUID id,
      DayOfWeek jour,
      UUID creneauId,
      LocalTime debut,
      LocalTime fin,
      UUID matiereId,
      String matiere,
      UUID salleId,
      String salle,
      String groupe,
      UUID enseignantId,
      String enseignant) {}

  public record VueVersion(
      UUID id, LocalDate valableDu, LocalDate valableAu, List<VueCours> cours) {}

  /**
   * Semaine type d'une classe : la version en vigueur à la date demandée, et la suivante si elle
   * est déjà publiée. {@code jeton} : à renvoyer en If-Match pour publier une nouvelle version.
   * {@code alertes} : conflits d'enseignant apparus depuis (affectation créée après la
   * publication).
   */
  public record VueSemaine(
      UUID classeId,
      String classe,
      CodeCycle codeCycle,
      ModeAppel modeAppel,
      int jeton,
      VueVersion enVigueur,
      VueVersion aVenir,
      List<String> alertes) {}

  /** Un cours (ou une demi-journée de titulaire) de la semaine d'un enseignant. */
  public record VueCoursEnseignant(
      DayOfWeek jour,
      LocalTime debut,
      LocalTime fin,
      UUID classeId,
      String classe,
      UUID matiereId,
      String matiere,
      String salle,
      String groupe,
      DemiJournee demiJournee) {}

  private final SemaineTypeRepository semaines;
  private final CoursTypeRepository cours;
  private final SeanceRepository seances;
  private final Journees journees;
  private final GenerateurSeances generateur;
  private final ReferentielScolaire referentiel;
  private final AffectationsScolaires affectations;
  private final PerimetreScolaire perimetre;
  private final JournalAudit journal;
  private final Clock horloge;

  public EmploiDuTempsService(
      SemaineTypeRepository semaines,
      CoursTypeRepository cours,
      SeanceRepository seances,
      Journees journees,
      GenerateurSeances generateur,
      ReferentielScolaire referentiel,
      AffectationsScolaires affectations,
      PerimetreScolaire perimetre,
      JournalAudit journal,
      Clock horloge) {
    this.semaines = semaines;
    this.cours = cours;
    this.seances = seances;
    this.journees = journees;
    this.generateur = generateur;
    this.referentiel = referentiel;
    this.affectations = affectations;
    this.perimetre = perimetre;
    this.journal = journal;
    this.horloge = horloge;
  }

  /** Semaine type de la classe à la date (aujourd'hui par défaut). */
  @PreAuthorize(Droits.LECTURE_SEMAINE)
  @Transactional(readOnly = true)
  public VueSemaine semaine(UUID classeId, LocalDate date) {
    // Le périmètre avant l'existence : même refus pour une classe inconnue ou hors périmètre.
    exigerClasseLisible(classeId);
    ClasseScolaire classe = referentiel.classe(classeId);
    LocalDate jour = date != null ? date : LocalDate.now(horloge);
    List<SemaineType> versions = semaines.findByClasseIdOrderByValableDuAsc(classeId);
    SemaineType enVigueur =
        versions.stream().filter(v -> v.estEnVigueurLe(jour)).findFirst().orElse(null);
    SemaineType aVenir =
        versions.stream().filter(v -> v.getValableDu().isAfter(jour)).findFirst().orElse(null);
    Libelles libelles = libelles();
    Enseignants enseignants = affectations.enseignantsLe(jour);
    Map<UUID, List<CoursType>> coursParVersion = coursDe(versions);
    CycleScolaire cycle = libelles.cycles.get(classe.cycleId());
    return new VueSemaine(
        classe.id(),
        classe.nom(),
        classe.codeCycle(),
        cycle == null ? ModeAppel.SEANCE : cycle.modeAppel(),
        versions.size(),
        vueVersion(enVigueur, classe, coursParVersion, libelles, enseignants),
        vueVersion(
            aVenir,
            classe,
            coursParVersion,
            libelles,
            affectations.enseignantsLe(aVenir == null ? jour : aVenir.getValableDu())),
        enVigueur == null
            ? List.of()
            : alertesEnseignant(classe, enVigueur, coursParVersion, jour, libelles, enseignants));
  }

  /**
   * Publie une nouvelle version de la semaine type de la classe à partir de {@code valableDu}.
   *
   * @param jeton le jeton lu (nombre de versions) : refus si une autre version a été publiée
   *     entre-temps
   */
  @PreAuthorize(Droits.GESTION)
  public VueSemaine publier(
      UUID classeId, int jeton, LocalDate valableDu, List<SaisieCours> saisie) {
    journees.verrouillerClasse(classeId);
    // Aucune journée ne se génère pendant la publication : la réconciliation les voit toutes.
    journees.verrouillerGeneration();
    ClasseScolaire classe = referentiel.classe(classeId);
    AnneeScolaireInfo annee = referentiel.annee(classe.anneeId());
    if (annee.cloturee()) {
      throw Erreurs.conflit("ANNEE_CLOTUREE", "L'année " + annee.libelle() + " est clôturée.");
    }
    Libelles libelles = libelles();
    CycleScolaire cycle = libelles.cycles.get(classe.cycleId());
    if (cycle == null || cycle.modeAppel() == ModeAppel.DEMI_JOURNEE) {
      throw Erreurs.conflit(
          "EDT_DEMI_JOURNEE",
          "La classe "
              + classe.nom()
              + " fait l'appel par demi-journée : pas d'emploi du temps par matière.");
    }
    List<SemaineType> versions = semaines.findByClasseIdOrderByValableDuAsc(classeId);
    if (jeton != versions.size()) {
      throw Erreurs.conflitDeVersion();
    }
    verifierDateEffet(annee, valableDu, versions.isEmpty());
    List<CoursType> nouveaux = valider(classe, saisie == null ? List.of() : saisie, libelles);
    verifierConflitsAvecLesAutresClasses(classe, valableDu, nouveaux, libelles);

    for (SemaineType v : versions) {
      if (!v.getValableDu().isBefore(valableDu)) {
        // Pas encore entrée en vigueur : remplacée avant d'avoir servi.
        v.retirer(horloge.instant());
        // Écrit tout de suite : la nouvelle version peut prendre la même date d'effet (unicité).
        semaines.saveAndFlush(v);
        coursDe(List.of(v))
            .getOrDefault(v.getId(), List.of())
            .forEach(
                c -> {
                  c.retirer(horloge.instant());
                  cours.save(c);
                });
        journal.consigner(
            "SEMAINE_TYPE_RETIREE",
            "SemaineType",
            v.getId(),
            Map.of("classe", classeId, "valableDu", v.getValableDu().toString()));
      } else if (v.valeEncoreLe(valableDu)) {
        v.terminerAu(valableDu);
        semaines.save(v);
      }
    }
    SemaineType version = semaines.save(SemaineType.publier(classe.anneeId(), classeId, valableDu));
    List<CoursType> enregistres = new ArrayList<>();
    for (CoursType c : nouveaux) {
      enregistres.add(
          cours.save(
              CoursType.creer(
                  version.getId(),
                  c.getJour(),
                  c.getCreneauId(),
                  c.getMatiereId(),
                  c.getSalleId(),
                  c.getGroupe())));
    }
    int retirees = reconcilierJourneesFutures(classe, valableDu, enregistres);
    Map<String, Object> details = new LinkedHashMap<>();
    details.put("classe", classeId);
    details.put("valableDu", valableDu.toString());
    details.put("cours", enregistres.size());
    details.put("seancesRetirees", retirees);
    journal.consigner("SEMAINE_TYPE_PUBLIEE", "SemaineType", version.getId(), details);
    return semaine(classeId, valableDu);
  }

  /**
   * La semaine de l'enseignant connecté, d'après ses affectations à la date : ses cours (moyen,
   * secondaire), et les demi-journées des classes dont il est le maître titulaire.
   */
  @PreAuthorize(Droits.ENSEIGNANT)
  @Transactional(readOnly = true)
  public List<VueCoursEnseignant> maSemaine(LocalDate date) {
    LocalDate jour = date != null ? date : LocalDate.now(horloge);
    UUID moi = Erreurs.utilisateurCourant();
    Enseignants enseignants = affectations.enseignantsLe(jour);
    Set<UUID> titulariats = new HashSet<>();
    enseignants
        .titulaires()
        .forEach(
            (classe, u) -> {
              if (u.equals(moi)) {
                titulariats.add(classe);
              }
            });
    Set<AffectationsScolaires.ClasseMatiere> enseignes = new HashSet<>();
    enseignants
        .parMatiere()
        .forEach(
            (cm, u) -> {
              if (u.equals(moi)) {
                enseignes.add(cm);
              }
            });
    if (titulariats.isEmpty() && enseignes.isEmpty()) {
      return List.of();
    }
    Libelles libelles = libelles();
    Map<UUID, String> nomsClasses = new HashMap<>();
    List<VueCoursEnseignant> resultat = new ArrayList<>();
    Set<UUID> classesEnseignees = new HashSet<>();
    enseignes.forEach(cm -> classesEnseignees.add(cm.classeId()));
    Set<UUID> toutes = new HashSet<>(classesEnseignees);
    toutes.addAll(titulariats);
    nomsClasses.putAll(referentiel.nomsClasses(toutes));

    List<SemaineType> versions = new ArrayList<>();
    for (UUID classeId : classesEnseignees) {
      semaines.findByClasseIdOrderByValableDuAsc(classeId).stream()
          .filter(v -> v.estEnVigueurLe(jour))
          .findFirst()
          .ifPresent(versions::add);
    }
    Map<UUID, List<CoursType>> coursParVersion = coursDe(versions);
    for (SemaineType v : versions) {
      for (CoursType c : coursParVersion.getOrDefault(v.getId(), List.of())) {
        if (!enseignes.contains(
            new AffectationsScolaires.ClasseMatiere(v.getClasseId(), c.getMatiereId()))) {
          continue;
        }
        CreneauScolaire cr = libelles.creneaux.get(c.getCreneauId());
        if (cr == null) {
          continue;
        }
        resultat.add(
            new VueCoursEnseignant(
                c.getJour(),
                cr.debut(),
                cr.fin(),
                v.getClasseId(),
                nomsClasses.get(v.getClasseId()),
                c.getMatiereId(),
                libelleMatiere(libelles, c.getMatiereId()),
                libelleSalle(libelles, c.getSalleId()),
                c.getGroupe(),
                null));
      }
    }
    if (!titulariats.isEmpty()) {
      Optional<AnneeEnCours> annee = referentiel.anneeEnCours();
      if (annee.isPresent()) {
        for (ClasseScolaire classe : referentiel.classes(annee.get().id())) {
          CycleScolaire cycle = libelles.cycles.get(classe.cycleId());
          if (!titulariats.contains(classe.id()) || cycle == null) {
            continue;
          }
          for (DayOfWeek j : DayOfWeek.values()) {
            for (Grille.Plage p : Grille.demiJournees(cycle, libelles.creneaux.values(), j)) {
              resultat.add(
                  new VueCoursEnseignant(
                      j,
                      p.debut(),
                      p.fin(),
                      classe.id(),
                      classe.nom(),
                      null,
                      null,
                      libelleSalle(libelles, classe.salleId()),
                      null,
                      p.demiJournee()));
            }
          }
        }
      }
    }
    resultat.sort(
        Comparator.comparing(VueCoursEnseignant::jour)
            .thenComparing(VueCoursEnseignant::debut)
            .thenComparing(v -> Objects.toString(v.classe(), "")));
    return resultat;
  }

  // --- Publication ---

  private void verifierDateEffet(AnneeScolaireInfo annee, LocalDate valableDu, boolean premiere) {
    if (valableDu == null) {
      throw Erreurs.invalide("EDT_DATE_EFFET", "La date d'effet est obligatoire.");
    }
    LocalDate aujourdhui = LocalDate.now(horloge);
    LocalDate auPlusTot = premiere ? aujourdhui : aujourdhui.plusDays(1);
    if (valableDu.isBefore(auPlusTot)) {
      throw Erreurs.invalide(
          "EDT_DATE_EFFET",
          premiere
              ? "Le premier emploi du temps d'une classe vaut au plus tôt aujourd'hui."
              : "Un nouvel emploi du temps prend effet au plus tôt demain : les séances passées et"
                  + " celles du jour restent telles quelles.");
    }
    if (valableDu.isBefore(annee.dateDebut()) || valableDu.isAfter(annee.dateFin())) {
      throw Erreurs.invalide(
          "EDT_DATE_EFFET",
          "La date d'effet est comprise dans l'année "
              + annee.libelle()
              + " (du "
              + annee.dateDebut()
              + " au "
              + annee.dateFin()
              + ").");
    }
  }

  /** Contrôle chaque cours saisi, puis les conflits au sein de la classe (créneau, groupe). */
  private List<CoursType> valider(
      ClasseScolaire classe, List<SaisieCours> saisie, Libelles libelles) {
    // Un identifiant de version provisoire : les cours ne sont pas encore enregistrés.
    UUID provisoire = UUID.randomUUID();
    List<CoursType> liste = new ArrayList<>();
    for (SaisieCours s : saisie) {
      if (s == null || s.jour() == null || s.creneauId() == null || s.matiereId() == null) {
        throw Erreurs.invalide(
            "COURS_INVALIDE", "Chaque cours a un jour, un créneau et une matière.");
      }
      CreneauScolaire creneau = libelles.creneaux.get(s.creneauId());
      if (creneau == null
          || !creneau.cycleId().equals(classe.cycleId())
          || !creneau.cours()
          || !creneau.actif()
          || !creneau.jours().contains(s.jour())) {
        throw Erreurs.invalide(
            "CRENEAU_INVALIDE",
            "Choisissez un créneau de cours actif de la grille du cycle de la classe, un jour où il"
                + " a lieu.");
      }
      MatiereScolaire matiere = libelles.matieres.get(s.matiereId());
      if (matiere == null || !matiere.actif() || !matiere.cycles().contains(classe.codeCycle())) {
        throw Erreurs.invalide(
            "MATIERE_HORS_CYCLE",
            "Choisissez une matière active enseignée dans le cycle de la classe.");
      }
      if (s.salleId() != null) {
        SalleScolaire salle = libelles.salles.get(s.salleId());
        if (salle == null || !salle.actif()) {
          throw Erreurs.invalide("SALLE_INVALIDE", "Salle introuvable ou inactive.");
        }
      }
      CoursType c =
          CoursType.creer(
              provisoire, s.jour(), s.creneauId(), s.matiereId(), s.salleId(), s.groupe());
      for (CoursType autre : liste) {
        if (c.occupeLaMemePlace(autre)) {
          throw Erreurs.conflit(
              "EDT_CONFLIT_CLASSE",
              "Deux cours de la classe le "
                  + jour(c.getJour())
                  + " à "
                  + creneau.debut()
                  + " : seuls deux groupes différents peuvent partager un créneau.");
        }
      }
      liste.add(c);
    }
    return liste;
  }

  /**
   * Salle et enseignant (d'après les affectations à la date d'effet) ne sont jamais à deux endroits
   * en même temps, au sein de la classe comme avec les versions des autres classes qui valent
   * encore à cette date.
   */
  private void verifierConflitsAvecLesAutresClasses(
      ClasseScolaire classe, LocalDate valableDu, List<CoursType> nouveaux, Libelles libelles) {
    Enseignants enseignants = affectations.enseignantsLe(valableDu);
    List<Place> places = new ArrayList<>();
    for (CoursType c : nouveaux) {
      places.add(place(classe.id(), classe.salleId(), c, libelles, enseignants));
    }
    Map<UUID, ClasseScolaire> classes = new HashMap<>();
    referentiel.classes(classe.anneeId()).forEach(k -> classes.put(k.id(), k));
    List<SemaineType> autres =
        semaines.findByAnneeId(classe.anneeId()).stream()
            .filter(v -> !v.getClasseId().equals(classe.id()) && v.valeEncoreLe(valableDu))
            .toList();
    List<Place> existantes = new ArrayList<>();
    Map<UUID, List<CoursType>> coursParVersion = coursDe(autres);
    for (SemaineType v : autres) {
      ClasseScolaire k = classes.get(v.getClasseId());
      if (k == null) {
        continue;
      }
      for (CoursType c : coursParVersion.getOrDefault(v.getId(), List.of())) {
        existantes.add(place(k.id(), k.salleId(), c, libelles, enseignants));
      }
    }
    for (int i = 0; i < places.size(); i++) {
      Place p = places.get(i);
      List<Place> comparees = new ArrayList<>(places.subList(i + 1, places.size()));
      comparees.addAll(existantes);
      for (Place autre : comparees) {
        if (!p.chevauche(autre)) {
          continue;
        }
        if (p.salleId() != null && p.salleId().equals(autre.salleId())) {
          throw Erreurs.conflit(
              "EDT_CONFLIT_SALLE",
              "La salle "
                  + libelleSalle(libelles, p.salleId())
                  + " est déjà occupée le "
                  + jour(p.jour())
                  + " à "
                  + autre.debut()
                  + (autre.classeId().equals(classe.id())
                      ? " par un autre cours de la classe."
                      : " par la classe " + classes.get(autre.classeId()).nom() + "."));
        }
        if (p.enseignantId() != null && p.enseignantId().equals(autre.enseignantId())) {
          throw Erreurs.conflit(
              "EDT_CONFLIT_ENSEIGNANT",
              "L'enseignant de "
                  + libelleMatiere(libelles, p.matiereId())
                  + " a déjà cours le "
                  + jour(p.jour())
                  + " à "
                  + autre.debut()
                  + (autre.classeId().equals(classe.id())
                      ? " dans la classe."
                      : " avec la classe " + classes.get(autre.classeId()).nom() + "."));
        }
      }
    }
  }

  /**
   * Journées futures déjà générées (annulation ou remplacement à l'avance) : les séances qui ne
   * correspondent plus à la nouvelle version sont retirées, les nouvelles générées ; une séance qui
   * correspond encore garde son annulation ou son remplaçant.
   */
  private int reconcilierJourneesFutures(
      ClasseScolaire classe, LocalDate valableDu, List<CoursType> nouveaux) {
    List<LocalDate> jours = journees.genereesDepuis(valableDu);
    if (jours.isEmpty()) {
      return 0;
    }
    Optional<AnneeEnCours> annee = referentiel.anneeEnCours();
    int retirees = 0;
    for (Seance s : seances.findByClasseIdAndDateGreaterThanEqual(classe.id(), valableDu)) {
      if (s.getCreneauId() != null && nouveaux.stream().noneMatch(s::correspondA)) {
        s.retirer(horloge.instant());
        seances.save(s);
        retirees++;
      }
    }
    if (annee.isPresent() && annee.get().id().equals(classe.anneeId())) {
      for (LocalDate d : jours) {
        generateur.generer(annee.get(), d, classe.id());
      }
    }
    return retirees;
  }

  // --- Lecture ---

  private VueVersion vueVersion(
      SemaineType v,
      ClasseScolaire classe,
      Map<UUID, List<CoursType>> coursParVersion,
      Libelles libelles,
      Enseignants enseignants) {
    if (v == null) {
      return null;
    }
    List<CoursType> liste = coursParVersion.getOrDefault(v.getId(), List.of());
    Set<UUID> enseignantsCites = new HashSet<>();
    liste.forEach(
        c ->
            enseignants
                .deLaMatiere(classe.id(), c.getMatiereId())
                .ifPresent(enseignantsCites::add));
    Map<UUID, String> noms = affectations.noms(enseignantsCites);
    List<VueCours> vues = new ArrayList<>();
    for (CoursType c : liste) {
      CreneauScolaire cr = libelles.creneaux.get(c.getCreneauId());
      UUID enseignant = enseignants.deLaMatiere(classe.id(), c.getMatiereId()).orElse(null);
      vues.add(
          new VueCours(
              c.getId(),
              c.getJour(),
              c.getCreneauId(),
              cr == null ? null : cr.debut(),
              cr == null ? null : cr.fin(),
              c.getMatiereId(),
              libelleMatiere(libelles, c.getMatiereId()),
              c.getSalleId(),
              libelleSalle(libelles, c.getSalleId()),
              c.getGroupe(),
              enseignant,
              enseignant == null ? null : noms.get(enseignant)));
    }
    vues.sort(
        Comparator.comparing(VueCours::jour)
            .thenComparing(c -> c.debut() == null ? LocalTime.MIDNIGHT : c.debut())
            .thenComparing(c -> Objects.toString(c.groupe(), "")));
    return new VueVersion(v.getId(), v.getValableDu(), v.getValableAu(), vues);
  }

  /** Conflits d'enseignant apparus depuis la publication (affectations créées ensuite). */
  private List<String> alertesEnseignant(
      ClasseScolaire classe,
      SemaineType version,
      Map<UUID, List<CoursType>> coursParVersion,
      LocalDate jour,
      Libelles libelles,
      Enseignants enseignants) {
    Map<UUID, ClasseScolaire> classes = new HashMap<>();
    referentiel.classes(classe.anneeId()).forEach(k -> classes.put(k.id(), k));
    List<SemaineType> autres =
        semaines.findByAnneeId(classe.anneeId()).stream()
            .filter(v -> !v.getClasseId().equals(classe.id()) && v.estEnVigueurLe(jour))
            .toList();
    Map<UUID, List<CoursType>> coursAutres = coursDe(autres);
    List<Place> existantes = new ArrayList<>();
    for (SemaineType v : autres) {
      ClasseScolaire k = classes.get(v.getClasseId());
      if (k != null) {
        coursAutres
            .getOrDefault(v.getId(), List.of())
            .forEach(c -> existantes.add(place(k.id(), k.salleId(), c, libelles, enseignants)));
      }
    }
    List<String> alertes = new ArrayList<>();
    for (CoursType c : coursParVersion.getOrDefault(version.getId(), List.of())) {
      Place p = place(classe.id(), classe.salleId(), c, libelles, enseignants);
      if (p.enseignantId() == null) {
        continue;
      }
      existantes.stream()
          .filter(a -> p.chevauche(a) && p.enseignantId().equals(a.enseignantId()))
          .findFirst()
          .ifPresent(
              a ->
                  alertes.add(
                      "L'enseignant de "
                          + libelleMatiere(libelles, p.matiereId())
                          + " a aussi cours le "
                          + jour(p.jour())
                          + " à "
                          + a.debut()
                          + " avec la classe "
                          + classes.get(a.classeId()).nom()
                          + "."));
    }
    return alertes;
  }

  /** Un cours placé dans le temps, avec sa salle effective et son enseignant. */
  private record Place(
      UUID classeId,
      DayOfWeek jour,
      LocalTime debut,
      LocalTime fin,
      UUID salleId,
      UUID matiereId,
      UUID enseignantId) {

    boolean chevauche(Place autre) {
      return jour == autre.jour && Regles.chevauchent(debut, fin, autre.debut, autre.fin);
    }
  }

  private static Place place(
      UUID classeId, UUID salleClasse, CoursType c, Libelles libelles, Enseignants enseignants) {
    CreneauScolaire cr = libelles.creneaux.get(c.getCreneauId());
    return new Place(
        classeId,
        c.getJour(),
        cr == null ? LocalTime.MIDNIGHT : cr.debut(),
        cr == null ? LocalTime.MIDNIGHT.plusMinutes(1) : cr.fin(),
        c.getSalleId() != null ? c.getSalleId() : salleClasse,
        c.getMatiereId(),
        enseignants.deLaMatiere(classeId, c.getMatiereId()).orElse(null));
  }

  private Map<UUID, List<CoursType>> coursDe(Collection<SemaineType> versions) {
    Map<UUID, List<CoursType>> parVersion = new HashMap<>();
    if (versions.isEmpty()) {
      return parVersion;
    }
    cours
        .findBySemaineTypeIdIn(versions.stream().map(SemaineType::getId).toList())
        .forEach(
            c -> parVersion.computeIfAbsent(c.getSemaineTypeId(), k -> new ArrayList<>()).add(c));
    return parVersion;
  }

  /** Libellés et grilles de l'école, lus une fois par requête. */
  private record Libelles(
      Map<UUID, CycleScolaire> cycles,
      Map<UUID, CreneauScolaire> creneaux,
      Map<UUID, MatiereScolaire> matieres,
      Map<UUID, SalleScolaire> salles) {}

  /**
   * Direction, censeur, secrétariat : toute l'école. Sinon, seul le surveillant passe le
   * {@code @PreAuthorize} : les classes de ses cycles aujourd'hui, quels que soient ses autres
   * rôles (enseignant, comptable) qui n'ouvrent rien ici. Même refus pour une classe inconnue.
   */
  private void exigerClasseLisible(UUID classeId) {
    if (Erreurs.aUnRole(RoleEcole.DIRECTEUR, RoleEcole.CENSEUR, RoleEcole.SECRETARIAT)) {
      perimetre.exigerClasse(classeId);
      return;
    }
    AnneeEtCycle ac = referentiel.anneesEtCyclesDesClasses(List.of(classeId)).get(classeId);
    if (ac == null
        || !affectations
            .mesCyclesSurveilles()
            .contains(new CycleSurveille(ac.anneeId(), ac.codeCycle()))) {
      throw PerimetreScolaire.horsPerimetre();
    }
  }

  private Libelles libelles() {
    Map<UUID, CycleScolaire> cycles = new HashMap<>();
    referentiel.cycles().forEach(c -> cycles.put(c.id(), c));
    Map<UUID, CreneauScolaire> creneaux = new LinkedHashMap<>();
    referentiel.creneaux().forEach(c -> creneaux.put(c.id(), c));
    Map<UUID, MatiereScolaire> matieres = new HashMap<>();
    referentiel.matieres().forEach(m -> matieres.put(m.id(), m));
    Map<UUID, SalleScolaire> salles = new HashMap<>();
    referentiel.salles().forEach(s -> salles.put(s.id(), s));
    return new Libelles(cycles, creneaux, matieres, salles);
  }

  private static String libelleMatiere(Libelles l, UUID matiereId) {
    MatiereScolaire m = matiereId == null ? null : l.matieres.get(matiereId);
    return m == null ? null : m.libelle();
  }

  private static String libelleSalle(Libelles l, UUID salleId) {
    SalleScolaire s = salleId == null ? null : l.salles.get(salleId);
    return s == null ? null : s.nom();
  }

  static String jour(DayOfWeek jour) {
    return switch (jour) {
      case MONDAY -> "lundi";
      case TUESDAY -> "mardi";
      case WEDNESDAY -> "mercredi";
      case THURSDAY -> "jeudi";
      case FRIDAY -> "vendredi";
      case SATURDAY -> "samedi";
      case SUNDAY -> "dimanche";
    };
  }
}
