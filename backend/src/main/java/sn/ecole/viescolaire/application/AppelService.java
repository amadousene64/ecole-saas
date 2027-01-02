package sn.ecole.viescolaire.application;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Arrays;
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
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.ecole.emploidutemps.SeancesScolaires;
import sn.ecole.emploidutemps.SeancesScolaires.SeanceScolaire;
import sn.ecole.inscription.ElevesDeClasse;
import sn.ecole.inscription.ElevesDeClasse.EleveInscrit;
import sn.ecole.personnel.AffectationsScolaires;
import sn.ecole.shared.application.JournalAudit;
import sn.ecole.shared.application.PerimetreScolaire;
import sn.ecole.shared.domain.ErreurMetier;
import sn.ecole.shared.domain.RoleEcole;
import sn.ecole.shared.domain.TypeErreur;
import sn.ecole.viescolaire.AppelEnregistre;
import sn.ecole.viescolaire.domain.Appel;
import sn.ecole.viescolaire.domain.AppelRepository;
import sn.ecole.viescolaire.domain.CorrectionTardive;
import sn.ecole.viescolaire.domain.CorrectionTardiveRepository;
import sn.ecole.viescolaire.domain.EtatAppel;
import sn.ecole.viescolaire.domain.FenetreAppel;
import sn.ecole.viescolaire.domain.Pointage;
import sn.ecole.viescolaire.domain.Presence;
import sn.ecole.viescolaire.domain.PresenceRepository;
import sn.ecole.viescolaire.domain.StatutPresence;

/**
 * Appel d'une séance, enregistré en une fois pour toute la classe :
 *
 * <ul>
 *   <li>par l'enseignant qui la fait (affecté, ou remplaçant désigné pour cette séance seulement),
 *       qui le corrige jusqu'à la fin de la journée ;
 *   <li>par la vie scolaire (direction, censeur, surveillant du cycle), qui peut le faire à sa
 *       place et le corriger aussi les jours suivants, avec un motif.
 * </ul>
 *
 * <p>Chaque écriture est journalisée, sans nom d'élève. Une séance inconnue, d'une autre école ou
 * que l'utilisateur ne fait ni ne suit reçoit le même refus.
 */
@Service
@Transactional
public class AppelService {

  /** Statut saisi pour un élève ; {@code heureArrivee} : pour un retard. */
  public record Saisie(UUID inscriptionId, StatutPresence statut, LocalTime heureArrivee) {}

  /** Élève et son statut, présent par défaut tant que l'appel n'est pas fait. */
  public record Ligne(EleveInscrit eleve, Pointage pointage) {}

  /**
   * {@code appel} et {@code faitPar} : null tant qu'il n'est pas fait ; {@code modifiable} :
   * maintenant, par cet utilisateur ; {@code motifRequis} : la journée est passée ; {@code
   * corrections} : celles des jours suivants, vides pour l'enseignant.
   */
  public record VueAppel(
      SeanceScolaire seance,
      EtatAppel etat,
      boolean modifiable,
      boolean motifRequis,
      Appel appel,
      String faitPar,
      List<Ligne> lignes,
      List<Correction> corrections) {}

  /** Appel fait ou corrigé après la journée, par la vie scolaire. */
  public record Correction(Instant le, String par, String motif) {

    /** Jamais le motif (texte libre) dans un journal applicatif. */
    @Override
    public String toString() {
      return "Correction[" + le + "]";
    }
  }

  /** La séance et le titre auquel l'utilisateur y accède. */
  private record Acces(SeanceScolaire seance, boolean vieScolaire) {}

  public record ResumeAppel(UUID seanceId, EtatAppel etat, int absents, int retards) {}

  private static final Set<StatutPresence> SIGNALES =
      Set.of(StatutPresence.ABSENT, StatutPresence.RETARD);

  private final AppelRepository appels;
  private final PresenceRepository presences;
  private final CorrectionTardiveRepository tardives;
  private final SeancesScolaires seances;
  private final ElevesDeClasse eleves;
  private final AffectationsScolaires equipe;
  private final PerimetreScolaire perimetre;
  private final JournalAudit journal;
  private final ApplicationEventPublisher publication;
  private final Clock horloge;

  public AppelService(
      AppelRepository appels,
      PresenceRepository presences,
      CorrectionTardiveRepository tardives,
      SeancesScolaires seances,
      ElevesDeClasse eleves,
      AffectationsScolaires equipe,
      PerimetreScolaire perimetre,
      JournalAudit journal,
      ApplicationEventPublisher publication,
      Clock horloge) {
    this.appels = appels;
    this.presences = presences;
    this.tardives = tardives;
    this.seances = seances;
    this.eleves = eleves;
    this.equipe = equipe;
    this.perimetre = perimetre;
    this.journal = journal;
    this.publication = publication;
    this.horloge = horloge;
  }

  /** Où en est l'appel de chacune de mes séances de la journée (aujourd'hui par défaut). */
  @PreAuthorize(Droits.ENSEIGNANT)
  public List<ResumeAppel> miens(LocalDate date) {
    List<SeanceScolaire> mes = seances.aMaCharge(date);
    if (mes.isEmpty()) {
      return List.of();
    }
    Map<UUID, Appel> parSeance = new HashMap<>();
    appels
        .findBySeanceIdIn(mes.stream().map(SeanceScolaire::id).toList())
        .forEach(a -> parSeance.put(a.getSeanceId(), a));
    Map<UUID, Integer> absents = new HashMap<>();
    Map<UUID, Integer> retards = new HashMap<>();
    if (!parSeance.isEmpty()) {
      List<UUID> ids = parSeance.values().stream().map(Appel::getId).toList();
      for (Presence p : presences.findByAppelIdInAndStatutIn(ids, SIGNALES)) {
        Map<UUID, Integer> total = p.getStatut() == StatutPresence.ABSENT ? absents : retards;
        total.merge(p.getAppelId(), 1, Integer::sum);
      }
    }
    LocalDateTime maintenant = LocalDateTime.now(horloge);
    List<ResumeAppel> resumes = new ArrayList<>();
    for (SeanceScolaire s : mes) {
      Appel appel = parSeance.get(s.id());
      UUID id = appel == null ? null : appel.getId();
      resumes.add(
          new ResumeAppel(
              s.id(),
              fenetre(s).etat(s.prevue(), appel != null, maintenant),
              absents.getOrDefault(id, 0),
              retards.getOrDefault(id, 0)));
    }
    return resumes;
  }

  /** La liste de la classe pour cette séance, avec le statut de chaque élève. */
  @PreAuthorize(Droits.APPEL)
  @Transactional(readOnly = true)
  public VueAppel feuille(UUID seanceId) {
    Acces acces = exigerAcces(seances.seance(seanceId));
    return vue(acces, appels.findBySeanceId(seanceId).orElse(null));
  }

  /**
   * Fait l'appel : une ligne par élève de la classe. La même saisie rejouée avec la même clé
   * (réseau coupé avant la réponse) renvoie l'appel déjà enregistré sans rien changer. Une saisie
   * différente est refusée, même avec la même clé : une absence cochée entre-temps ne se perd pas
   * en silence.
   *
   * @param motif obligatoire quand la journée est passée (vie scolaire), ignoré sinon
   */
  @PreAuthorize(Droits.APPEL)
  public VueAppel faire(UUID seanceId, UUID cleIdempotence, List<Saisie> saisies, String motif) {
    Objects.requireNonNull(cleIdempotence);
    Acces acces = exigerAcces(seances.verrouiller(seanceId));
    SeanceScolaire s = acces.seance();
    Optional<Appel> existant = appels.findBySeanceId(s.id());
    if (existant.isPresent()) {
      if (existant.get().estLaSaisie(cleIdempotence) && identique(existant.get(), saisies)) {
        return vue(acces, existant.get());
      }
      throw conflit(
          "APPEL_DEJA_FAIT", "L'appel de cette séance est déjà fait : rechargez-le pour corriger.");
    }
    exigerOuverte(acces, false);
    String motifTardif = motifTardif(s, motif);
    Map<UUID, Pointage> pointages = pointages(s, saisies, eleves.inscrits(s.classeId(), s.date()));
    Appel appel =
        appels.save(
            Appel.faire(
                new Appel.Cours(
                    s.id(),
                    s.anneeId(),
                    s.classeId(),
                    s.date(),
                    s.debut(),
                    s.matiereId(),
                    s.groupe()),
                utilisateurCourant(),
                cleIdempotence,
                horloge.instant()));
    pointages.forEach((id, p) -> presences.save(Presence.de(appel.getId(), id, p)));
    noterTardive(appel, motifTardif);
    journal.consigner(
        "APPEL_FAIT",
        "Seance",
        s.id(),
        Map.of(
            "date", s.date().toString(),
            "classe", s.classeId(),
            "eleves", pointages.size(),
            "absents", compter(pointages, StatutPresence.ABSENT),
            "retards", compter(pointages, StatutPresence.RETARD),
            "vieScolaire", acces.vieScolaire()));
    annoncer(appel, motifTardif);
    return vue(acces, appel);
  }

  private boolean identique(Appel appel, List<Saisie> saisies) {
    Map<UUID, Pointage> enregistres = new HashMap<>();
    presencesDe(appel).forEach((id, p) -> enregistres.put(id, p.pointage()));
    Map<UUID, Pointage> envoyes = new HashMap<>();
    for (Saisie saisie : saisies) {
      boolean retard = saisie.statut() == StatutPresence.RETARD && saisie.heureArrivee() != null;
      if (saisie.statut() == StatutPresence.RETARD && !retard) {
        return false;
      }
      envoyes.put(
          saisie.inscriptionId(),
          new Pointage(saisie.statut(), retard ? saisie.heureArrivee() : null));
    }
    return enregistres.equals(envoyes);
  }

  /**
   * Corrige l'appel : le jour même, ou plus tard par la vie scolaire avec un motif. Sans
   * changement, rien n'est écrit.
   */
  @PreAuthorize(Droits.APPEL)
  public VueAppel corriger(UUID seanceId, int version, List<Saisie> saisies, String motif) {
    Acces acces = exigerAcces(seances.verrouiller(seanceId));
    SeanceScolaire s = acces.seance();
    Appel appel =
        appels
            .findBySeanceId(s.id())
            .orElseThrow(() -> conflit("APPEL_NON_FAIT", "L'appel n'est pas encore fait."));
    if (!Objects.equals(version, appel.getVersion())) {
      throw conflit(
          "CONFLIT_VERSION",
          "La donnée a été modifiée entre-temps : rechargez-la puis recommencez.");
    }
    exigerOuverte(acces, true);
    String motifTardif = motifTardif(s, motif);
    Map<UUID, Presence> connues = presencesDe(appel);
    Map<UUID, Pointage> pointages = pointages(s, saisies, elevesDe(s, connues));
    List<Map<String, Object>> changements = new ArrayList<>();
    pointages.forEach((id, p) -> appliquer(appel, connues.get(id), id, p, changements));
    if (!changements.isEmpty()) {
      appel.noterCorrection();
      appels.save(appel);
      noterTardive(appel, motifTardif);
      journal.consigner(
          "APPEL_CORRIGE",
          "Seance",
          s.id(),
          Map.of(
              "date", s.date().toString(),
              "classe", s.classeId(),
              "changements", changements,
              "vieScolaire", acces.vieScolaire()));
      annoncer(appel, motifTardif);
    }
    return vue(acces, appel);
  }

  /** Corrige ou ajoute la présence d'un élève, et note le changement (identifiants seulement). */
  private void appliquer(
      Appel appel,
      Presence connue,
      UUID inscriptionId,
      Pointage nouveau,
      List<Map<String, Object>> changements) {
    String avant = connue == null ? "NON_LISTE" : texte(connue.pointage());
    if (connue == null) {
      presences.save(Presence.de(appel.getId(), inscriptionId, nouveau));
    } else if (connue.corriger(nouveau)) {
      presences.save(connue);
    } else {
      return;
    }
    changements.add(Map.of("inscription", inscriptionId, "avant", avant, "apres", texte(nouveau)));
  }

  private static String texte(Pointage p) {
    return p.heureArrivee() == null ? p.statut().name() : p.statut() + " " + p.heureArrivee();
  }

  // ---

  private VueAppel vue(Acces acces, Appel appel) {
    SeanceScolaire s = acces.seance();
    LocalDateTime maintenant = LocalDateTime.now(horloge);
    FenetreAppel fenetre = fenetre(s);
    EtatAppel etat = fenetre.etat(s.prevue(), appel != null, maintenant);
    List<Ligne> lignes = new ArrayList<>();
    if (etat == EtatAppel.ANNULE) {
      // Séance annulée, même après l'appel : aucune liste.
      return new VueAppel(s, etat, false, false, appel, null, lignes, List.of());
    }
    if (appel != null) {
      Map<UUID, Presence> connues = presencesDe(appel);
      for (EleveInscrit e : elevesDe(s, connues)) {
        Presence p = connues.get(e.inscriptionId());
        lignes.add(new Ligne(e, p == null ? Pointage.PRESENT : p.pointage()));
      }
    } else {
      Set<UUID> horsGroupe = horsGroupe(s);
      for (EleveInscrit e : eleves.inscrits(s.classeId(), s.date())) {
        lignes.add(
            new Ligne(
                e,
                horsGroupe.contains(e.inscriptionId())
                    ? new Pointage(StatutPresence.HORS_GROUPE, null)
                    : Pointage.PRESENT));
      }
    }
    List<CorrectionTardive> notees =
        appel != null && acces.vieScolaire()
            ? tardives.findByAppelIdOrderByFaiteLe(appel.getId())
            : List.of();
    Map<UUID, String> noms = appel == null ? Map.of() : equipe.noms(auteurs(appel, notees));
    return new VueAppel(
        s,
        etat,
        fenetre.ouverte(etat, maintenant, acces.vieScolaire()),
        fenetre.passee(maintenant),
        appel,
        appel == null ? null : noms.get(appel.getFaitPar()),
        lignes,
        notees.stream()
            .map(c -> new Correction(c.getFaiteLe(), noms.get(c.getFaitePar()), c.getMotif()))
            .toList());
  }

  private static Set<UUID> auteurs(Appel appel, List<CorrectionTardive> notees) {
    Set<UUID> auteurs = new HashSet<>();
    auteurs.add(appel.getFaitPar());
    notees.forEach(c -> auteurs.add(c.getFaitePar()));
    return auteurs;
  }

  /** Motif d'un changement fait après la journée ; null le jour même. */
  private String motifTardif(SeanceScolaire s, String motif) {
    return fenetre(s).passee(LocalDateTime.now(horloge)) ? CorrectionTardive.motif(motif) : null;
  }

  /** Annonce l'appel du jour ; une saisie d'un autre jour (avec motif) ne prévient personne. */
  private void annoncer(Appel appel, String motifTardif) {
    if (motifTardif == null) {
      publication.publishEvent(new AppelEnregistre(appel.getId(), appel.getDate()));
    }
  }

  private void noterTardive(Appel appel, String motif) {
    if (motif != null) {
      tardives.save(
          CorrectionTardive.noter(appel.getId(), motif, utilisateurCourant(), horloge.instant()));
    }
  }

  /** Élèves de l'appel, et ceux entrés dans la classe depuis. */
  private List<EleveInscrit> elevesDe(SeanceScolaire s, Map<UUID, Presence> connues) {
    Map<UUID, EleveInscrit> tous = new LinkedHashMap<>();
    eleves.parInscriptions(connues.keySet()).forEach(e -> tous.put(e.inscriptionId(), e));
    eleves.inscrits(s.classeId(), s.date()).forEach(e -> tous.putIfAbsent(e.inscriptionId(), e));
    return List.copyOf(tous.values());
  }

  private Map<UUID, Presence> presencesDe(Appel appel) {
    Map<UUID, Presence> connues = new HashMap<>();
    presences.findByAppelId(appel.getId()).forEach(p -> connues.put(p.getInscriptionId(), p));
    return connues;
  }

  /** D'après le dernier appel du même cours, les élèves qui ne sont pas dans ce demi-groupe. */
  private Set<UUID> horsGroupe(SeanceScolaire s) {
    if (s.groupe() == null) {
      return Set.of();
    }
    return appels
        .findFirstByClasseIdAndMatiereIdAndGroupeOrderByDateDescDebutDesc(
            s.classeId(), s.matiereId(), s.groupe())
        .map(a -> Set.copyOf(horsGroupe(a)))
        .orElse(Set.of());
  }

  private List<UUID> horsGroupe(Appel appel) {
    return presences.findByAppelId(appel.getId()).stream()
        .filter(p -> p.getStatut() == StatutPresence.HORS_GROUPE)
        .map(Presence::getInscriptionId)
        .toList();
  }

  /**
   * Une saisie par élève attendu, ni plus ni moins : si la liste de la classe a changé depuis la
   * lecture, l'enseignant la recharge plutôt que de manquer un élève.
   */
  private Map<UUID, Pointage> pointages(
      SeanceScolaire s, List<Saisie> saisies, List<EleveInscrit> attendus) {
    if (attendus.isEmpty()) {
      throw conflit("CLASSE_SANS_ELEVE", "Aucun élève n'est inscrit dans cette classe.");
    }
    Map<UUID, Pointage> pointages = new LinkedHashMap<>();
    LocalTime derniereArrivee = fenetre(s).derniereArrivee(s.fin(), LocalDateTime.now(horloge));
    for (Saisie saisie : saisies) {
      Pointage p =
          Pointage.valider(
              saisie.statut(),
              saisie.heureArrivee(),
              s.debut(),
              derniereArrivee,
              s.groupe() != null);
      if (pointages.put(saisie.inscriptionId(), p) != null) {
        throw new ErreurMetier(
            "ELEVE_EN_DOUBLE", TypeErreur.INVALIDE, "Un élève figure deux fois dans l'appel.");
      }
    }
    Set<UUID> ids = new HashSet<>();
    attendus.forEach(e -> ids.add(e.inscriptionId()));
    if (!ids.equals(pointages.keySet())) {
      throw conflit(
          "LISTE_MODIFIEE", "La liste de la classe a changé : rechargez-la puis recommencez.");
    }
    return pointages;
  }

  private static long compter(Map<UUID, Pointage> pointages, StatutPresence statut) {
    return pointages.values().stream().filter(p -> p.statut() == statut).count();
  }

  private static FenetreAppel fenetre(SeanceScolaire s) {
    return new FenetreAppel(s.date(), s.debut());
  }

  private void exigerOuverte(Acces acces, boolean fait) {
    SeanceScolaire s = acces.seance();
    LocalDateTime maintenant = LocalDateTime.now(horloge);
    FenetreAppel fenetre = fenetre(s);
    EtatAppel etat = fenetre.etat(s.prevue(), fait, maintenant);
    if (fenetre.ouverte(etat, maintenant, acces.vieScolaire())) {
      return;
    }
    throw switch (etat) {
      case ANNULE -> conflit("SEANCE_ANNULEE", "Cette séance est annulée : aucun appel à faire.");
      case PAS_OUVERT ->
          conflit("APPEL_PAS_OUVERT", "L'appel s'ouvre 10 minutes avant le début de la séance.");
      default ->
          conflit("APPEL_CLOS", "La journée est passée : seule la vie scolaire peut corriger.");
    };
  }

  /**
   * La vie scolaire suit la séance, ou l'utilisateur la fait. Un autre jour, l'enseignant doit
   * encore voir la classe : ni le remplaçant, ni un enseignant qui l'a quittée depuis ne relit ses
   * anciennes listes.
   */
  private Acces exigerAcces(Optional<SeanceScolaire> seance) {
    SeanceScolaire s = seance.orElseThrow(PerimetreScolaire::horsPerimetre);
    if (aUnRole(RoleEcole.DIRECTEUR, RoleEcole.CENSEUR, RoleEcole.SURVEILLANT)
        && seances.surveille(s)) {
      return new Acces(s, true);
    }
    boolean mienne = aUnRole(RoleEcole.ENSEIGNANT) && utilisateurCourant().equals(s.enseignantId());
    if (mienne && (s.date().equals(LocalDate.now(horloge)) || relitEncore(s))) {
      return new Acces(s, false);
    }
    throw PerimetreScolaire.horsPerimetre();
  }

  private static boolean aUnRole(RoleEcole... roles) {
    Set<String> autorites = new HashSet<>();
    SecurityContextHolder.getContext()
        .getAuthentication()
        .getAuthorities()
        .forEach(a -> autorites.add(a.getAuthority()));
    return Arrays.stream(roles).anyMatch(r -> autorites.contains(r.autorite()));
  }

  private boolean relitEncore(SeanceScolaire s) {
    return !s.remplacee() && perimetre.voitClasse(s.classeId());
  }

  private static UUID utilisateurCourant() {
    return UUID.fromString(SecurityContextHolder.getContext().getAuthentication().getName());
  }

  private static ErreurMetier conflit(String code, String message) {
    return new ErreurMetier(code, TypeErreur.CONFLIT, message);
  }
}
