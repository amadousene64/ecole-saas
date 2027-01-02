package sn.ecole.emploidutemps.application;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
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
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.ecole.emploidutemps.SeancesAnnulees;
import sn.ecole.emploidutemps.domain.CauseAnnulation;
import sn.ecole.emploidutemps.domain.JourNonTravaille;
import sn.ecole.emploidutemps.domain.JourNonTravailleRepository;
import sn.ecole.emploidutemps.domain.Journees;
import sn.ecole.emploidutemps.domain.Regles;
import sn.ecole.emploidutemps.domain.Seance;
import sn.ecole.emploidutemps.domain.SeanceRepository;
import sn.ecole.etablissement.CodeCycle;
import sn.ecole.etablissement.ReferentielScolaire;
import sn.ecole.etablissement.ReferentielScolaire.AnneeEnCours;
import sn.ecole.etablissement.ReferentielScolaire.ClasseScolaire;
import sn.ecole.etablissement.ReferentielScolaire.MatiereScolaire;
import sn.ecole.etablissement.ReferentielScolaire.SalleScolaire;
import sn.ecole.personnel.AffectationsScolaires;
import sn.ecole.personnel.AffectationsScolaires.CycleSurveille;
import sn.ecole.personnel.AffectationsScolaires.Enseignants;
import sn.ecole.shared.application.AppartenanceService;
import sn.ecole.shared.application.JournalAudit;
import sn.ecole.shared.application.PerimetreScolaire;
import sn.ecole.shared.domain.ContexteTenant;
import sn.ecole.shared.domain.RoleEcole;

/**
 * Séances d'une journée : lecture (générées à la première lecture), annulation, rétablissement,
 * remplaçant, annulation en masse et jour non travaillé. Chaque écriture est journalisée ; chaque
 * annulation publie {@link SeancesAnnulees}.
 */
@Service
@Transactional
public class SeanceService {

  /** Portée d'une annulation en masse. */
  public enum Portee {
    ECOLE,
    CYCLE,
    ENSEIGNANT,
    CLASSE
  }

  /**
   * Séance et ses libellés. {@code enseignantId} : l'enseignant qui fait l'appel (le remplaçant
   * s'il y en a un). {@code enseignantPrevuId}, {@code cause} et {@code motif} : nuls pour
   * l'enseignant, qui voit seulement « annulée ».
   */
  public record VueSeance(
      Seance seance,
      String classe,
      CodeCycle codeCycle,
      String matiere,
      String salle,
      UUID enseignantPrevuId,
      UUID enseignantId,
      String enseignant,
      CauseAnnulation cause,
      String motif) {}

  private final SeanceRepository seances;
  private final JourNonTravailleRepository joursNonTravailles;
  private final GenerateurSeances generateur;
  private final Journees journees;
  private final ReferentielScolaire referentiel;
  private final AffectationsScolaires affectations;
  private final AppartenanceService appartenances;
  private final PerimetreScolaire perimetre;
  private final JournalAudit journal;
  private final ApplicationEventPublisher publication;
  private final Clock horloge;

  public SeanceService(
      SeanceRepository seances,
      JourNonTravailleRepository joursNonTravailles,
      GenerateurSeances generateur,
      Journees journees,
      ReferentielScolaire referentiel,
      AffectationsScolaires affectations,
      AppartenanceService appartenances,
      PerimetreScolaire perimetre,
      JournalAudit journal,
      ApplicationEventPublisher publication,
      Clock horloge) {
    this.seances = seances;
    this.joursNonTravailles = joursNonTravailles;
    this.generateur = generateur;
    this.journees = journees;
    this.referentiel = referentiel;
    this.affectations = affectations;
    this.appartenances = appartenances;
    this.perimetre = perimetre;
    this.journal = journal;
    this.publication = publication;
    this.horloge = horloge;
  }

  /** Séances de la journée (aujourd'hui par défaut), filtrées par classe ou par cycle. */
  @PreAuthorize(Droits.GESTION)
  public List<VueSeance> duJour(LocalDate date, UUID classeId, CodeCycle cycle) {
    return lister(date, classeId, cycle);
  }

  /**
   * Séances d'aujourd'hui des classes de mes cycles (surveillant) : ni les autres jours, ni les
   * cycles d'une affectation passée ou à venir.
   */
  @PreAuthorize(Droits.SURVEILLANCE)
  public List<VueSeance> deMesCycles() {
    LocalDate jour = generateur.aujourdhui();
    generateur.garantir(jour);
    Map<UUID, ClasseScolaire> classes = classes(jour);
    Set<CycleSurveille> cycles = affectations.mesCyclesSurveilles();
    List<Seance> retenues =
        seances.findByDateOrderByDebutAsc(jour).stream()
            .filter(s -> dansMesCycles(s, classes, cycles))
            .toList();
    return vues(retenues, jour, classes, true);
  }

  /**
   * Mes séances de la journée : celles que j'enseigne sans remplaçant, et celles où je remplace.
   * L'enseignant ne génère que la journée d'aujourd'hui : un autre jour n'a que les séances déjà
   * générées (par la direction ou le censeur).
   */
  @PreAuthorize(Droits.ENSEIGNANT)
  public List<VueSeance> miennes(LocalDate date) {
    LocalDate jour = date != null ? date : generateur.aujourdhui();
    if (jour.equals(generateur.aujourdhui())) {
      generateur.garantir(jour);
    }
    UUID moi = Erreurs.utilisateurCourant();
    Enseignants enseignants = affectations.enseignantsLe(jour);
    List<Seance> mes =
        seances.findByDateOrderByDebutAsc(jour).stream()
            .filter(s -> moi.equals(enseignantEffectif(s, enseignants)))
            .toList();
    return vues(mes, jour, classes(jour), false);
  }

  /**
   * Annule une séance du jour ou à venir (direction, censeur), motif obligatoire : absence de
   * l'enseignant ou autre cause (AUTRE par défaut).
   */
  @PreAuthorize(Droits.GESTION)
  public VueSeance annuler(UUID id, int version, CauseAnnulation cause, String motif) {
    Seance s = charger(id);
    Erreurs.verifierVersion(version, s);
    CauseAnnulation retenue = cause == null ? CauseAnnulation.AUTRE : cause;
    if (retenue != CauseAnnulation.ABSENCE_ENSEIGNANT && retenue != CauseAnnulation.AUTRE) {
      throw Erreurs.invalide(
          "CAUSE_INVALIDE",
          "Pour une annulation en masse ou un jour non travaillé, utilisez l'action dédiée.");
    }
    if (s.getDate().isBefore(generateur.aujourdhui())) {
      throw Erreurs.conflit("SEANCE_PASSEE", "Une séance passée ne s'annule plus.");
    }
    exigerNonTerminee(s);
    if (retenue == CauseAnnulation.ABSENCE_ENSEIGNANT) {
      exigerSansRemplacant(s);
    }
    return annulerEtPublier(s, retenue, motif);
  }

  /**
   * Le surveillant annule une séance du jour d'une classe de ses cycles : l'enseignant est absent.
   * Aucune autre cause, aucun autre jour.
   */
  @PreAuthorize(Droits.SURVEILLANCE)
  public VueSeance signalerAbsenceEnseignant(UUID id, int version) {
    // Ses cycles seulement, quels que soient ses autres rôles ; même refus pour une séance
    // inconnue ou hors de ses cycles.
    LocalDate aujourdhui = generateur.aujourdhui();
    Optional<Seance> trouvee = seances.findById(id);
    if (trouvee.isEmpty()
        || !dansMesCycles(
            trouvee.get(), classes(trouvee.get().getDate()), affectations.mesCyclesSurveilles())) {
      throw PerimetreScolaire.horsPerimetre();
    }
    Seance s = trouvee.get();
    Erreurs.verifierVersion(version, s);
    if (!s.getDate().equals(aujourdhui)) {
      throw Erreurs.conflit(
          "SEANCE_HORS_JOUR", "Le surveillant annule seulement une séance du jour.");
    }
    exigerNonTerminee(s);
    exigerSansRemplacant(s);
    return annulerEtPublier(s, CauseAnnulation.ABSENCE_ENSEIGNANT, "Absence de l'enseignant");
  }

  /** Une séance terminée ne s'annule plus : son appel a pu être fait. */
  private void exigerNonTerminee(Seance s) {
    if (s.estTermineeA(LocalDateTime.now(horloge))) {
      throw Erreurs.conflit(
          "SEANCE_TERMINEE", "Cette séance est terminée : elle ne s'annule plus.");
    }
  }

  /** Avec un remplaçant, la séance a lieu : l'absence de l'enseignant prévu ne l'annule pas. */
  private static void exigerSansRemplacant(Seance s) {
    if (s.getRemplacantId() != null) {
      throw Erreurs.conflit(
          "SEANCE_REMPLACEE",
          "Un remplaçant est désigné pour cette séance : retirez-le avant de l'annuler.");
    }
  }

  /** La classe de la séance est d'un cycle que l'utilisateur surveille, pour son année. */
  private static boolean dansMesCycles(
      Seance s, Map<UUID, ClasseScolaire> classes, Set<CycleSurveille> cycles) {
    ClasseScolaire classe = classes.get(s.getClasseId());
    return classe != null
        && cycles.contains(new CycleSurveille(classe.anneeId(), classe.codeCycle()));
  }

  private VueSeance annulerEtPublier(Seance s, CauseAnnulation cause, String motif) {
    s.annuler(cause, motif);
    seances.save(s);
    journal.consigner(
        "SEANCE_ANNULEE",
        "Seance",
        s.getId(),
        Map.of("date", s.getDate().toString(), "classe", s.getClasseId(), "cause", cause));
    publication.publishEvent(new SeancesAnnulees(s.getDate(), List.of(s.getId()), false));
    return vue(s);
  }

  /**
   * Rétablit une séance annulée qui n'a pas commencé (jamais celles d'un jour non travaillé).
   * Refusé si, entre-temps, un remplacement donnerait deux cours au même moment à celui qui la
   * fait.
   */
  @PreAuthorize(Droits.GESTION)
  public VueSeance retablir(UUID id, int version) {
    Seance s = charger(id);
    Erreurs.verifierVersion(version, s);
    if (s.aCommenceA(LocalDateTime.now(horloge))) {
      throw Erreurs.conflit("SEANCE_COMMENCEE", "Cette séance a commencé : elle reste annulée.");
    }
    // Comme à la désignation : un remplacement simultané attend, puis se voit ici.
    journees.verrouillerGeneration();
    if (!s.estPrevue()) {
      Enseignants enseignants = affectations.enseignantsLe(s.getDate());
      exigerSansDoubleCours(s, enseignantEffectif(s, enseignants), enseignants);
    }
    s.retablir();
    seances.save(s);
    journal.consigner(
        "SEANCE_RETABLIE",
        "Seance",
        id,
        Map.of("date", s.getDate().toString(), "classe", s.getClasseId()));
    return vue(s);
  }

  /**
   * Désigne le remplaçant d'une séance du jour ou à venir : un enseignant de l'école, libre à cette
   * heure-là. Il fait l'appel de cette séance seulement.
   */
  @PreAuthorize(Droits.GESTION)
  public VueSeance designerRemplacant(UUID id, int version, UUID remplacant) {
    Seance s = charger(id);
    Erreurs.verifierVersion(version, s);
    if (s.estTermineeA(LocalDateTime.now(horloge))) {
      throw Erreurs.conflit("SEANCE_TERMINEE", "Cette séance est terminée.");
    }
    if (remplacant == null
        || !appartenances
            .rolesPour(ContexteTenant.exiger(), remplacant)
            .contains(RoleEcole.ENSEIGNANT)) {
      throw Erreurs.invalide("ROLE_REQUIS", "Cette personne n'est pas enseignante dans l'école.");
    }
    Enseignants enseignants = affectations.enseignantsLe(s.getDate());
    if (remplacant.equals(enseignantPrevu(s, enseignants))) {
      throw Erreurs.invalide(
          "REMPLACANT_INVALIDE", "C'est déjà l'enseignant prévu pour cette séance.");
    }
    generateur.garantir(s.getDate());
    // Deux désignations simultanées du même remplaçant ne passent pas toutes les deux.
    journees.verrouillerGeneration();
    if (!coursAuMemeMoment(s, remplacant, enseignants).isEmpty()) {
      throw Erreurs.conflit("REMPLACANT_OCCUPE", "Ce remplaçant a déjà un cours au même moment.");
    }
    s.designerRemplacant(remplacant);
    seances.save(s);
    journal.consigner(
        "SEANCE_REMPLACANT",
        "Seance",
        id,
        Map.of(
            "date", s.getDate().toString(), "classe", s.getClasseId(), "remplacant", remplacant));
    return vue(s);
  }

  /**
   * Celui à qui la séance revient (rétablie, ou son remplaçant retiré) a pu être désigné remplaçant
   * ailleurs à la même heure pendant qu'il était libre. Un conflit entre deux cours de ses seules
   * affectations, sans remplacement, reste signalé sans blocage, comme dans la semaine type.
   */
  private void exigerSansDoubleCours(Seance s, UUID personne, Enseignants enseignants) {
    if (personne == null) {
      return;
    }
    boolean remplaceIci = personne.equals(s.getRemplacantId());
    boolean occupe =
        coursAuMemeMoment(s, personne, enseignants).stream()
            .anyMatch(autre -> remplaceIci || autre.getRemplacantId() != null);
    if (occupe) {
      throw Erreurs.conflit(
          "REMPLACANT_OCCUPE",
          "La personne qui ferait cette séance a maintenant un autre cours au même moment :"
              + " changez d'abord le remplacement.");
    }
  }

  /** Les autres séances prévues que cette personne fait à des heures qui chevauchent celle-ci. */
  private List<Seance> coursAuMemeMoment(Seance s, UUID personne, Enseignants enseignants) {
    return seances.findByDateOrderByDebutAsc(s.getDate()).stream()
        .filter(autre -> !autre.getId().equals(s.getId()) && autre.estPrevue())
        .filter(s::chevauche)
        .filter(autre -> personne.equals(enseignantEffectif(autre, enseignants)))
        .toList();
  }

  /**
   * Retire le remplaçant d'une séance pas encore terminée : celui qui a fait l'appel d'une séance
   * passée ou terminée ne change plus.
   */
  @PreAuthorize(Droits.GESTION)
  public VueSeance retirerRemplacant(UUID id, int version) {
    Seance s = charger(id);
    Erreurs.verifierVersion(version, s);
    if (s.estTermineeA(LocalDateTime.now(horloge))) {
      throw Erreurs.conflit(
          "SEANCE_TERMINEE", "Cette séance est terminée : son remplaçant ne change plus.");
    }
    if (s.getRemplacantId() == null) {
      return vue(s);
    }
    // Annulée, la séance n'occupe personne : le contrôle se fera à son rétablissement.
    if (s.estPrevue()) {
      journees.verrouillerGeneration();
      Enseignants enseignants = affectations.enseignantsLe(s.getDate());
      exigerSansDoubleCours(s, enseignantPrevu(s, enseignants), enseignants);
    }
    s.retirerRemplacant();
    seances.save(s);
    journal.consigner(
        "SEANCE_REMPLACANT_RETIRE",
        "Seance",
        id,
        Map.of("date", s.getDate().toString(), "classe", s.getClasseId()));
    return vue(s);
  }

  /**
   * Annule les séances prévues et pas encore terminées d'une journée (aujourd'hui ou plus tard)
   * pour toute l'école, un cycle, un enseignant ou une classe. Renvoie le nombre de séances
   * annulées. Seul le jour non travaillé annule aussi les séances terminées.
   */
  @PreAuthorize(Droits.GESTION)
  public int annulerEnMasse(
      LocalDate date,
      Portee portee,
      CodeCycle cycle,
      UUID enseignantId,
      UUID classeId,
      String motif) {
    Objects.requireNonNull(portee, "portee");
    String motifPropre = Regles.motif(motif);
    AnneeEnCours annee = journeeAVenir(date);
    Object cible =
        switch (portee) {
          case ECOLE -> "ECOLE";
          case CYCLE -> exiger(cycle, "le cycle");
          case ENSEIGNANT -> exiger(enseignantId, "l'enseignant");
          case CLASSE -> exiger(classeId, "la classe");
        };
    Map<UUID, ClasseScolaire> classes = new HashMap<>();
    referentiel.classes(annee.id()).forEach(c -> classes.put(c.id(), c));
    if (portee == Portee.CLASSE && !classes.containsKey(classeId)) {
      throw Erreurs.introuvable("CLASSE_INTROUVABLE", "Classe introuvable dans l'année en cours.");
    }
    if (portee == Portee.ENSEIGNANT
        && !appartenances
            .rolesPour(ContexteTenant.exiger(), enseignantId)
            .contains(RoleEcole.ENSEIGNANT)) {
      throw Erreurs.introuvable("ENSEIGNANT_INTROUVABLE", "Enseignant introuvable dans l'école.");
    }
    generateur.garantir(date);
    Enseignants enseignants = affectations.enseignantsLe(date);
    LocalDateTime maintenant = LocalDateTime.now(horloge);
    List<UUID> annulees = new ArrayList<>();
    for (Seance s : seances.findByDateOrderByDebutAsc(date)) {
      if (!s.estPrevue() || s.estTermineeA(maintenant)) {
        continue;
      }
      boolean concernee =
          switch (portee) {
            case ECOLE -> true;
            case CYCLE ->
                classes.containsKey(s.getClasseId())
                    && classes.get(s.getClasseId()).codeCycle() == cycle;
            case ENSEIGNANT -> enseignantId.equals(enseignantEffectif(s, enseignants));
            case CLASSE -> classeId.equals(s.getClasseId());
          };
      if (concernee) {
        s.annuler(CauseAnnulation.ANNULATION_GROUPEE, motifPropre);
        seances.save(s);
        annulees.add(s.getId());
      }
    }
    Map<String, Object> details = new LinkedHashMap<>();
    details.put("date", date.toString());
    details.put("portee", portee);
    details.put("cible", cible);
    details.put("nombre", annulees.size());
    journal.consigner("SEANCES_ANNULEES", "Tenant", ContexteTenant.exiger(), details);
    if (!annulees.isEmpty()) {
      publication.publishEvent(new SeancesAnnulees(date, annulees, false));
    }
    return annulees.size();
  }

  /**
   * Déclare la journée non travaillée (fête décrétée au dernier moment), utilisable le jour même :
   * toutes ses séances sont annulées, même avec un appel déjà fait (l'appel neutralise alors les
   * absences saisies et n'envoie aucune notification), et aucune n'y est plus générée.
   */
  @PreAuthorize(Droits.GESTION)
  public int declarerJourNonTravaille(LocalDate date, String motif) {
    String motifPropre = Regles.motif(motif);
    journeeAVenir(date);
    if (joursNonTravailles.existsByDate(date)) {
      throw Erreurs.conflit("JOUR_DEJA_DECLARE", "Cette journée est déjà déclarée non travaillée.");
    }
    // Les séances d'abord (journée pas encore générée), puis la marque qui en bloque de nouvelles.
    generateur.garantir(date);
    JourNonTravaille jour = joursNonTravailles.save(JourNonTravaille.declarer(date, motifPropre));
    List<UUID> annulees = new ArrayList<>();
    for (Seance s : seances.findByDateOrderByDebutAsc(date)) {
      s.annuler(CauseAnnulation.JOUR_NON_TRAVAILLE, motifPropre);
      seances.save(s);
      annulees.add(s.getId());
    }
    journal.consigner(
        "JOUR_NON_TRAVAILLE",
        "JourNonTravaille",
        jour.getId(),
        Map.of("date", date.toString(), "seances", annulees.size()));
    publication.publishEvent(new SeancesAnnulees(date, annulees, true));
    return annulees.size();
  }

  /** Jours déclarés non travaillés de l'année en cours. */
  @PreAuthorize(Droits.GESTION)
  @Transactional(readOnly = true)
  public List<JourNonTravaille> joursNonTravailles() {
    return referentiel
        .anneeEnCours()
        .map(a -> joursNonTravailles.findByDateBetweenOrderByDate(a.dateDebut(), a.dateFin()))
        .orElse(List.of());
  }

  // ---

  /** Séances de la journée dans le périmètre (le surveillant : les classes de ses cycles). */
  private List<VueSeance> lister(LocalDate date, UUID classeId, CodeCycle cycle) {
    LocalDate jour = date != null ? date : generateur.aujourdhui();
    if (classeId != null) {
      perimetre.exigerClasse(classeId);
    }
    generateur.garantir(jour);
    List<Seance> liste = seances.findByDateOrderByDebutAsc(jour);
    Set<UUID> visibles =
        perimetre.filtrer(liste.stream().map(Seance::getClasseId).distinct().toList());
    Map<UUID, ClasseScolaire> classes = classes(jour);
    List<Seance> retenues =
        liste.stream()
            .filter(x -> visibles.contains(x.getClasseId()))
            .filter(x -> classeId == null || classeId.equals(x.getClasseId()))
            .filter(
                x ->
                    cycle == null
                        || (classes.containsKey(x.getClasseId())
                            && classes.get(x.getClasseId()).codeCycle() == cycle))
            .toList();
    return vues(retenues, jour, classes, true);
  }

  /** Aujourd'hui ou plus tard, dans l'année en cours. */
  private AnneeEnCours journeeAVenir(LocalDate date) {
    if (date == null) {
      throw Erreurs.invalide("DATE_REQUISE", "Choisissez la journée.");
    }
    if (date.isBefore(generateur.aujourdhui())) {
      throw Erreurs.conflit("JOURNEE_PASSEE", "Une journée passée ne se modifie plus.");
    }
    return generateur
        .anneeDe(date)
        .orElseThrow(
            () -> Erreurs.invalide("HORS_ANNEE", "Cette date n'est pas dans l'année en cours."));
  }

  private static Object exiger(Object valeur, String quoi) {
    if (valeur == null) {
      throw Erreurs.invalide("CIBLE_REQUISE", "Choisissez " + quoi + ".");
    }
    return valeur;
  }

  /**
   * La séance, si l'utilisateur voit sa classe. Hors de toute l'école (surveillant), même refus
   * pour une séance inconnue ou hors périmètre.
   */
  private Seance charger(UUID id) {
    Optional<Seance> s = seances.findById(id);
    if (!perimetre.toutLEcole() && (s.isEmpty() || !perimetre.voitClasse(s.get().getClasseId()))) {
      throw PerimetreScolaire.horsPerimetre();
    }
    return s.orElseThrow(() -> Erreurs.introuvable("SEANCE_INTROUVABLE", "Séance introuvable."));
  }

  /** L'enseignant affecté : la matière dans la classe, ou le maître titulaire (demi-journée). */
  static UUID enseignantPrevu(Seance s, Enseignants enseignants) {
    return s.getMatiereId() != null
        ? enseignants.deLaMatiere(s.getClasseId(), s.getMatiereId()).orElse(null)
        : enseignants.titulaire(s.getClasseId()).orElse(null);
  }

  /** Celui qui fait l'appel : le remplaçant s'il y en a un, sinon l'enseignant affecté. */
  static UUID enseignantEffectif(Seance s, Enseignants enseignants) {
    return s.getRemplacantId() != null ? s.getRemplacantId() : enseignantPrevu(s, enseignants);
  }

  private Map<UUID, ClasseScolaire> classes(LocalDate jour) {
    Map<UUID, ClasseScolaire> classes = new HashMap<>();
    generateur
        .anneeDe(jour)
        .ifPresent(a -> referentiel.classes(a.id()).forEach(c -> classes.put(c.id(), c)));
    return classes;
  }

  /** Séances d'une journée, passée ou d'aujourd'hui, que l'utilisateur suit pour l'appel. */
  @PreAuthorize(Droits.SUIVI)
  public List<VueSeance> aSurveiller(LocalDate date) {
    LocalDate jour = date != null ? date : generateur.aujourdhui();
    if (jour.isAfter(generateur.aujourdhui()) || generateur.anneeDe(jour).isEmpty()) {
      return List.of();
    }
    boolean direction = Erreurs.aUnRole(RoleEcole.DIRECTEUR, RoleEcole.CENSEUR);
    // Seule la direction génère une autre journée qu'aujourd'hui.
    if (direction || jour.equals(generateur.aujourdhui())) {
      generateur.garantir(jour);
    }
    Map<UUID, ClasseScolaire> classes = classes(jour);
    List<Seance> liste = seances.findByDateOrderByDebutAsc(jour);
    if (!direction) {
      Set<CycleSurveille> cycles = affectations.mesCyclesSurveilles();
      liste = liste.stream().filter(s -> dansMesCycles(s, classes, cycles)).toList();
    }
    return vues(liste, jour, classes, true);
  }

  /** L'utilisateur suit l'appel de ce cycle, pour une séance de l'année en cours. */
  @PreAuthorize(Droits.SUIVI)
  @Transactional(readOnly = true)
  public boolean surveille(UUID anneeId, CodeCycle cycle, LocalDate date) {
    if (generateur.anneeDe(date).filter(a -> a.id().equals(anneeId)).isEmpty()) {
      return false;
    }
    return Erreurs.aUnRole(RoleEcole.DIRECTEUR, RoleEcole.CENSEUR)
        || affectations.mesCyclesSurveilles().contains(new CycleSurveille(anneeId, cycle));
  }

  /** La séance et ses libellés, pour l'appel ; le module appelant contrôle qui peut le faire. */
  @PreAuthorize(Droits.APPEL)
  @Transactional(readOnly = true)
  public VueSeance pourAppel(Seance s) {
    return vue(s);
  }

  private VueSeance vue(Seance s) {
    Map<UUID, ClasseScolaire> classes = new HashMap<>();
    referentiel.classes(s.getAnneeId()).forEach(c -> classes.put(c.id(), c));
    return vues(List.of(s), s.getDate(), classes, true).getFirst();
  }

  private List<VueSeance> vues(
      List<Seance> liste, LocalDate jour, Map<UUID, ClasseScolaire> classes, boolean motifs) {
    if (liste.isEmpty()) {
      return List.of();
    }
    Enseignants enseignants = affectations.enseignantsLe(jour);
    Map<UUID, String> matieres = new HashMap<>();
    referentiel.matieres().forEach((MatiereScolaire m) -> matieres.put(m.id(), m.libelle()));
    Map<UUID, String> salles = new HashMap<>();
    referentiel.salles().forEach((SalleScolaire s) -> salles.put(s.id(), s.nom()));
    Set<UUID> personnes = new HashSet<>();
    liste.forEach(
        s -> {
          UUID e = enseignantEffectif(s, enseignants);
          if (e != null) {
            personnes.add(e);
          }
        });
    Map<UUID, String> noms = affectations.noms(personnes);
    List<VueSeance> vues = new ArrayList<>();
    for (Seance s : liste) {
      ClasseScolaire classe = classes.get(s.getClasseId());
      UUID salle =
          s.getSalleId() != null ? s.getSalleId() : classe == null ? null : classe.salleId();
      UUID effectif = enseignantEffectif(s, enseignants);
      vues.add(
          new VueSeance(
              s,
              classe == null ? null : classe.nom(),
              classe == null ? null : classe.codeCycle(),
              s.getMatiereId() == null ? null : matieres.get(s.getMatiereId()),
              salle == null ? null : salles.get(salle),
              // Le remplaçant (vue sans motifs) n'a pas à savoir qui il remplace.
              motifs ? enseignantPrevu(s, enseignants) : null,
              effectif,
              effectif == null ? null : noms.get(effectif),
              motifs ? s.getCauseAnnulation() : null,
              motifs ? s.getMotifAnnulation() : null));
    }
    vues.sort(
        Comparator.comparing((VueSeance v) -> v.seance().getDebut())
            .thenComparing(v -> Objects.toString(v.classe(), ""))
            .thenComparing(v -> Objects.toString(v.seance().getGroupe(), "")));
    return vues;
  }
}
