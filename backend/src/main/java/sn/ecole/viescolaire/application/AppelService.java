package sn.ecole.viescolaire.application;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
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
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.ecole.emploidutemps.SeancesScolaires;
import sn.ecole.emploidutemps.SeancesScolaires.SeanceScolaire;
import sn.ecole.inscription.ElevesDeClasse;
import sn.ecole.inscription.ElevesDeClasse.EleveInscrit;
import sn.ecole.shared.application.JournalAudit;
import sn.ecole.shared.application.PerimetreScolaire;
import sn.ecole.shared.domain.ErreurMetier;
import sn.ecole.shared.domain.TypeErreur;
import sn.ecole.viescolaire.domain.Appel;
import sn.ecole.viescolaire.domain.AppelRepository;
import sn.ecole.viescolaire.domain.EtatAppel;
import sn.ecole.viescolaire.domain.FenetreAppel;
import sn.ecole.viescolaire.domain.Pointage;
import sn.ecole.viescolaire.domain.Presence;
import sn.ecole.viescolaire.domain.PresenceRepository;
import sn.ecole.viescolaire.domain.StatutPresence;

/**
 * Appel d'une séance par l'enseignant qui la fait : l'enseignant affecté, ou le remplaçant désigné
 * pour cette séance seulement. L'appel s'enregistre en une fois pour toute la classe, puis se
 * corrige jusqu'à la fin de la journée. Chaque écriture est journalisée, sans nom d'élève.
 *
 * <p>Une séance inconnue, d'une autre école ou d'un autre enseignant reçoit le même refus.
 */
@Service
@Transactional
public class AppelService {

  /** Statut saisi pour un élève ; {@code heureArrivee} : pour un retard. */
  public record Saisie(UUID inscriptionId, StatutPresence statut, LocalTime heureArrivee) {}

  /** Élève et son statut, présent par défaut tant que l'appel n'est pas fait. */
  public record Ligne(EleveInscrit eleve, Pointage pointage) {}

  /** {@code appel} : null tant qu'il n'est pas fait ; {@code modifiable} : maintenant. */
  public record VueAppel(
      SeanceScolaire seance, EtatAppel etat, boolean modifiable, Appel appel, List<Ligne> lignes) {}

  public record ResumeAppel(UUID seanceId, EtatAppel etat, int absents, int retards) {}

  private static final Set<StatutPresence> SIGNALES =
      Set.of(StatutPresence.ABSENT, StatutPresence.RETARD);

  private final AppelRepository appels;
  private final PresenceRepository presences;
  private final SeancesScolaires seances;
  private final ElevesDeClasse eleves;
  private final PerimetreScolaire perimetre;
  private final JournalAudit journal;
  private final Clock horloge;

  public AppelService(
      AppelRepository appels,
      PresenceRepository presences,
      SeancesScolaires seances,
      ElevesDeClasse eleves,
      PerimetreScolaire perimetre,
      JournalAudit journal,
      Clock horloge) {
    this.appels = appels;
    this.presences = presences;
    this.seances = seances;
    this.eleves = eleves;
    this.perimetre = perimetre;
    this.journal = journal;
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
  @PreAuthorize(Droits.ENSEIGNANT)
  @Transactional(readOnly = true)
  public VueAppel feuille(UUID seanceId) {
    SeanceScolaire s = exigerMienne(seances.seance(seanceId));
    return vue(s, appels.findBySeanceId(s.id()).orElse(null));
  }

  /**
   * Fait l'appel : une ligne par élève de la classe. La même saisie rejouée avec la même clé
   * (réseau coupé avant la réponse) renvoie l'appel déjà enregistré sans rien changer. Une saisie
   * différente est refusée, même avec la même clé : une absence cochée entre-temps ne se perd pas
   * en silence.
   */
  @PreAuthorize(Droits.ENSEIGNANT)
  public VueAppel faire(UUID seanceId, UUID cleIdempotence, List<Saisie> saisies) {
    Objects.requireNonNull(cleIdempotence);
    SeanceScolaire s = exigerMienne(seances.verrouiller(seanceId));
    Optional<Appel> existant = appels.findBySeanceId(s.id());
    if (existant.isPresent()) {
      if (existant.get().estLaSaisie(cleIdempotence) && identique(existant.get(), saisies)) {
        return vue(s, existant.get());
      }
      throw conflit(
          "APPEL_DEJA_FAIT", "L'appel de cette séance est déjà fait : rechargez-le pour corriger.");
    }
    exigerOuverte(s, false);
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
    journal.consigner(
        "APPEL_FAIT",
        "Seance",
        s.id(),
        Map.of(
            "date", s.date().toString(),
            "classe", s.classeId(),
            "eleves", pointages.size(),
            "absents", compter(pointages, StatutPresence.ABSENT),
            "retards", compter(pointages, StatutPresence.RETARD)));
    return vue(s, appel);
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

  /** Corrige l'appel, jusqu'à la fin de la journée. Sans changement, rien n'est écrit. */
  @PreAuthorize(Droits.ENSEIGNANT)
  public VueAppel corriger(UUID seanceId, int version, List<Saisie> saisies) {
    SeanceScolaire s = exigerMienne(seances.verrouiller(seanceId));
    Appel appel =
        appels
            .findBySeanceId(s.id())
            .orElseThrow(() -> conflit("APPEL_NON_FAIT", "L'appel n'est pas encore fait."));
    if (!Objects.equals(version, appel.getVersion())) {
      throw conflit(
          "CONFLIT_VERSION",
          "La donnée a été modifiée entre-temps : rechargez-la puis recommencez.");
    }
    exigerOuverte(s, true);
    Map<UUID, Presence> connues = presencesDe(appel);
    Map<UUID, Pointage> pointages = pointages(s, saisies, elevesDe(s, connues));
    List<Map<String, Object>> changements = new ArrayList<>();
    pointages.forEach((id, p) -> appliquer(appel, connues.get(id), id, p, changements));
    if (!changements.isEmpty()) {
      appel.noterCorrection();
      appels.save(appel);
      journal.consigner(
          "APPEL_CORRIGE",
          "Seance",
          s.id(),
          Map.of("date", s.date().toString(), "classe", s.classeId(), "changements", changements));
    }
    return vue(s, appel);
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

  private VueAppel vue(SeanceScolaire s, Appel appel) {
    LocalDateTime maintenant = LocalDateTime.now(horloge);
    FenetreAppel fenetre = fenetre(s);
    EtatAppel etat = fenetre.etat(s.prevue(), appel != null, maintenant);
    List<Ligne> lignes = new ArrayList<>();
    if (etat == EtatAppel.ANNULE) {
      // Séance annulée, même après l'appel : aucune liste.
      return new VueAppel(s, etat, false, appel, lignes);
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
    return new VueAppel(s, etat, fenetre.ouverte(etat, maintenant), appel, lignes);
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

  private void exigerOuverte(SeanceScolaire s, boolean fait) {
    LocalDateTime maintenant = LocalDateTime.now(horloge);
    FenetreAppel fenetre = fenetre(s);
    EtatAppel etat = fenetre.etat(s.prevue(), fait, maintenant);
    if (fenetre.ouverte(etat, maintenant)) {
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
   * La séance est faite par l'utilisateur. Un autre jour, il doit encore voir la classe : ni le
   * remplaçant, ni un enseignant qui a quitté la classe depuis ne relit ses anciennes listes.
   */
  private SeanceScolaire exigerMienne(Optional<SeanceScolaire> seance) {
    UUID moi = utilisateurCourant();
    LocalDate aujourdhui = LocalDate.now(horloge);
    return seance
        .filter(s -> moi.equals(s.enseignantId()))
        .filter(s -> s.date().equals(aujourdhui) || relitEncore(s))
        .orElseThrow(PerimetreScolaire::horsPerimetre);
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
