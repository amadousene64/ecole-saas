package sn.ecole.viescolaire.application;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.ecole.emploidutemps.SeancesScolaires;
import sn.ecole.emploidutemps.SeancesScolaires.SeanceScolaire;
import sn.ecole.inscription.ContactsEleve;
import sn.ecole.inscription.ContactsEleve.Contact;
import sn.ecole.inscription.ElevesDeClasse;
import sn.ecole.inscription.ElevesDeClasse.EleveInscrit;
import sn.ecole.shared.application.JournalAudit;
import sn.ecole.shared.application.PerimetreScolaire;
import sn.ecole.viescolaire.domain.Appel;
import sn.ecole.viescolaire.domain.AppelRepository;
import sn.ecole.viescolaire.domain.EtatAppel;
import sn.ecole.viescolaire.domain.FenetreAppel;
import sn.ecole.viescolaire.domain.Pointage;
import sn.ecole.viescolaire.domain.Presence;
import sn.ecole.viescolaire.domain.PresenceRepository;
import sn.ecole.viescolaire.domain.StatutPresence;

/**
 * Suivi des appels d'une journée par la vie scolaire : où en est chaque appel, et quels élèves sont
 * absents ou en retard. La direction et le censeur suivent toute l'école, le surveillant ses
 * cycles. Une séance annulée ne signale plus personne.
 */
@Service
@Transactional
public class SuiviAppelsService {

  public record LigneAppel(SeanceScolaire seance, EtatAppel etat, int absents, int retards) {}

  /** Élève absent ou en retard à au moins une séance de la journée. */
  public record EleveSignale(
      EleveInscrit eleve, SeanceScolaire classe, List<SeanceSignalee> seances) {}

  public record SeanceSignalee(SeanceScolaire seance, Pointage pointage) {}

  public record Suivi(LocalDate date, List<LigneAppel> appels, List<EleveSignale> eleves) {}

  /** Au-delà, prévenir la famille d'une absence n'a plus lieu d'être : plus de téléphones. */
  static final int JOURS_CONTACTS = 7;

  private static final Set<StatutPresence> SIGNALES =
      Set.of(StatutPresence.ABSENT, StatutPresence.RETARD);

  private final AppelRepository appels;
  private final PresenceRepository presences;
  private final SeancesScolaires seances;
  private final ElevesDeClasse eleves;
  private final ContactsEleve contacts;
  private final JournalAudit journal;
  private final Clock horloge;

  public SuiviAppelsService(
      AppelRepository appels,
      PresenceRepository presences,
      SeancesScolaires seances,
      ElevesDeClasse eleves,
      ContactsEleve contacts,
      JournalAudit journal,
      Clock horloge) {
    this.appels = appels;
    this.presences = presences;
    this.seances = seances;
    this.eleves = eleves;
    this.contacts = contacts;
    this.journal = journal;
    this.horloge = horloge;
  }

  /** Appels de la journée (aujourd'hui par défaut) ; rien pour une journée à venir. */
  @PreAuthorize(Droits.VIE_SCOLAIRE)
  public Suivi duJour(LocalDate date) {
    LocalDateTime maintenant = LocalDateTime.now(horloge);
    LocalDate jour = date != null ? date : maintenant.toLocalDate();
    List<SeanceScolaire> suivies = seances.aSurveiller(jour);
    Map<UUID, Appel> faits = faits(suivies);
    Map<UUID, List<Presence>> signales = signales(faits, suivies);
    List<LigneAppel> lignes = new ArrayList<>();
    for (SeanceScolaire s : suivies) {
      List<Presence> ici = signales.getOrDefault(s.id(), List.of());
      int absents = (int) ici.stream().filter(p -> p.getStatut() == StatutPresence.ABSENT).count();
      lignes.add(
          new LigneAppel(
              s,
              new FenetreAppel(s.date(), s.debut())
                  .etat(s.prevue(), faits.containsKey(s.id()), maintenant),
              absents,
              ici.size() - absents));
    }
    return new Suivi(jour, lignes, parEleve(suivies, signales));
  }

  /**
   * Responsables à joindre pour un élève signalé absent ou en retard ce jour-là (aujourd'hui par
   * défaut, {@link #JOURS_CONTACTS} jours au plus en arrière), dans une classe suivie par
   * l'utilisateur ; sinon, même refus que pour un élève inconnu. Chaque lecture est journalisée.
   */
  @PreAuthorize(Droits.VIE_SCOLAIRE)
  public List<Contact> contacts(UUID inscriptionId, LocalDate date) {
    LocalDate aujourdhui = LocalDate.now(horloge);
    LocalDate jour = date != null ? date : aujourdhui;
    if (jour.isBefore(aujourdhui.minusDays(JOURS_CONTACTS))) {
      throw PerimetreScolaire.horsPerimetre();
    }
    List<SeanceScolaire> suivies = seances.aSurveiller(jour);
    boolean signale =
        signales(faits(suivies), suivies).values().stream()
            .flatMap(List::stream)
            .anyMatch(p -> p.getInscriptionId().equals(inscriptionId));
    if (!signale) {
      throw PerimetreScolaire.horsPerimetre();
    }
    journal.consigner(
        "CONTACTS_ABSENT_LUS", "Inscription", inscriptionId, Map.of("date", jour.toString()));
    return contacts.aJoindre(inscriptionId);
  }

  // ---

  /** Appels faits, par séance. */
  private Map<UUID, Appel> faits(List<SeanceScolaire> suivies) {
    Map<UUID, Appel> faits = new HashMap<>();
    if (!suivies.isEmpty()) {
      appels
          .findBySeanceIdIn(suivies.stream().map(SeanceScolaire::id).toList())
          .forEach(a -> faits.put(a.getSeanceId(), a));
    }
    return faits;
  }

  /** Absences et retards des séances qui ont eu lieu, par séance. */
  private Map<UUID, List<Presence>> signales(Map<UUID, Appel> faits, List<SeanceScolaire> suivies) {
    Map<UUID, UUID> seanceParAppel = new HashMap<>();
    for (SeanceScolaire s : suivies) {
      if (s.prevue() && faits.containsKey(s.id())) {
        seanceParAppel.put(faits.get(s.id()).getId(), s.id());
      }
    }
    Map<UUID, List<Presence>> signales = new HashMap<>();
    if (!seanceParAppel.isEmpty()) {
      for (Presence p : presences.findByAppelIdInAndStatutIn(seanceParAppel.keySet(), SIGNALES)) {
        UUID seance = seanceParAppel.get(p.getAppelId());
        signales.computeIfAbsent(seance, x -> new ArrayList<>()).add(p);
      }
    }
    return signales;
  }

  /** Une ligne par élève, avec ses séances dans l'ordre de la journée ; par classe puis par nom. */
  private List<EleveSignale> parEleve(
      List<SeanceScolaire> suivies, Map<UUID, List<Presence>> signales) {
    Map<UUID, List<SeanceSignalee>> parInscription = new LinkedHashMap<>();
    for (SeanceScolaire s : suivies) {
      for (Presence p : signales.getOrDefault(s.id(), List.of())) {
        parInscription
            .computeIfAbsent(p.getInscriptionId(), x -> new ArrayList<>())
            .add(new SeanceSignalee(s, p.pointage()));
      }
    }
    List<EleveSignale> lignes = new ArrayList<>();
    for (EleveInscrit e : eleves.parInscriptions(parInscription.keySet())) {
      List<SeanceSignalee> siennes = parInscription.get(e.inscriptionId());
      lignes.add(new EleveSignale(e, siennes.getFirst().seance(), siennes));
    }
    // Tri stable : les élèves arrivent déjà par nom.
    lignes.sort(
        Comparator.comparing(
            (EleveSignale l) -> l.classe().classe(),
            Comparator.nullsLast(Comparator.naturalOrder())));
    return lignes;
  }
}
