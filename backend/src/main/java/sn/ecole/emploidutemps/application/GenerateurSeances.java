package sn.ecole.emploidutemps.application;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import sn.ecole.emploidutemps.domain.CoursType;
import sn.ecole.emploidutemps.domain.CoursTypeRepository;
import sn.ecole.emploidutemps.domain.JourNonTravailleRepository;
import sn.ecole.emploidutemps.domain.Journees;
import sn.ecole.emploidutemps.domain.Seance;
import sn.ecole.emploidutemps.domain.SemaineType;
import sn.ecole.emploidutemps.domain.SemaineTypeRepository;
import sn.ecole.etablissement.ModeAppel;
import sn.ecole.etablissement.ReferentielScolaire;
import sn.ecole.etablissement.ReferentielScolaire.AnneeEnCours;
import sn.ecole.etablissement.ReferentielScolaire.ClasseScolaire;
import sn.ecole.etablissement.ReferentielScolaire.CreneauScolaire;
import sn.ecole.etablissement.ReferentielScolaire.CycleScolaire;

/**
 * Génère les séances d'une journée de l'année en cours, une seule fois par école : la journée est
 * marquée, puis chaque séance s'insère au plus une fois (deux générations simultanées donnent les
 * mêmes séances, sans doublon ni erreur).
 *
 * <p>Déterministe : versions de semaine type et affectations sont datées, donc une journée passée
 * se génère à l'identique à sa première lecture. Pas de séance un jour férié ou de vacances, un
 * jour déclaré non travaillé, hors des dates de l'année, ni un jour absent de la grille.
 */
@Component
class GenerateurSeances {

  private final ReferentielScolaire referentiel;
  private final SemaineTypeRepository semaines;
  private final CoursTypeRepository cours;
  private final JourNonTravailleRepository joursNonTravailles;
  private final Journees journees;
  private final Clock horloge;

  GenerateurSeances(
      ReferentielScolaire referentiel,
      SemaineTypeRepository semaines,
      CoursTypeRepository cours,
      JourNonTravailleRepository joursNonTravailles,
      Journees journees,
      Clock horloge) {
    this.referentiel = referentiel;
    this.semaines = semaines;
    this.cours = cours;
    this.joursNonTravailles = joursNonTravailles;
    this.journees = journees;
    this.horloge = horloge;
  }

  LocalDate aujourdhui() {
    return LocalDate.now(horloge);
  }

  /** L'année en cours, si elle contient la date. */
  Optional<AnneeEnCours> anneeDe(LocalDate date) {
    return referentiel
        .anneeEnCours()
        .filter(a -> !date.isBefore(a.dateDebut()) && !date.isAfter(a.dateFin()));
  }

  /**
   * Jours passés qu'une lecture peut encore générer : au-delà, les horaires et le mode d'appel
   * actuels (non datés) ne décrivent plus sûrement la journée, qui reste sans séance.
   */
  static final int JOURS_RATTRAPES = 7;

  /**
   * Génère la journée si elle ne l'a pas encore été ; sans effet hors de l'année en cours, ni plus
   * de {@link #JOURS_RATTRAPES} jours dans le passé.
   */
  @Transactional(propagation = Propagation.MANDATORY)
  void garantir(LocalDate date) {
    if (date.isBefore(aujourdhui().minusDays(JOURS_RATTRAPES)) || journees.estGeneree(date)) {
      return;
    }
    Optional<AnneeEnCours> annee = anneeDe(date);
    if (annee.isEmpty()) {
      return;
    }
    // Sous verrou : une publication de semaine type ou un calendrier modifié en même temps attend.
    journees.verrouillerGeneration();
    if (journees.marquer(date)) {
      generer(annee.get(), date, null);
    }
  }

  /** Vrai si aucune séance n'a lieu ce jour-là (chômé, non travaillé). */
  boolean estChome(UUID anneeId, LocalDate date) {
    return joursNonTravailles.existsByDate(date)
        || referentiel.joursChomes(anneeId).stream().anyMatch(p -> p.contient(date));
  }

  /**
   * Insère les séances manquantes de la journée, pour toutes les classes ou pour une seule ({@code
   * seuleClasse}) ; celles qui existent déjà (annulées, remplacées) restent telles quelles.
   */
  @Transactional(propagation = Propagation.MANDATORY)
  void generer(AnneeEnCours annee, LocalDate date, UUID seuleClasse) {
    if (estChome(annee.id(), date)) {
      return;
    }
    DayOfWeek jour = date.getDayOfWeek();
    Map<UUID, CycleScolaire> cycles = new HashMap<>();
    referentiel.cycles().forEach(c -> cycles.put(c.id(), c));
    List<CreneauScolaire> creneaux = referentiel.creneaux();
    Map<UUID, CreneauScolaire> creneauParId = new HashMap<>();
    creneaux.forEach(c -> creneauParId.put(c.id(), c));
    Map<UUID, SemaineType> versionParClasse = new HashMap<>();
    for (SemaineType s : semaines.findByAnneeId(annee.id())) {
      if (s.estEnVigueurLe(date)) {
        versionParClasse.put(s.getClasseId(), s);
      }
    }
    Map<UUID, List<CoursType>> coursParVersion = new HashMap<>();
    if (!versionParClasse.isEmpty()) {
      cours
          .findBySemaineTypeIdIn(
              versionParClasse.values().stream().map(SemaineType::getId).toList())
          .forEach(
              c ->
                  coursParVersion
                      .computeIfAbsent(c.getSemaineTypeId(), k -> new ArrayList<>())
                      .add(c));
    }
    UUID auteur = Erreurs.utilisateurCourant();
    for (ClasseScolaire classe : referentiel.classes(annee.id())) {
      if (seuleClasse != null && !seuleClasse.equals(classe.id())) {
        continue;
      }
      CycleScolaire cycle = cycles.get(classe.cycleId());
      if (cycle == null) {
        continue;
      }
      if (cycle.modeAppel() == ModeAppel.DEMI_JOURNEE) {
        for (Grille.Plage p : Grille.demiJournees(cycle, creneaux, jour)) {
          journees.inserer(
              Seance.demiJournee(
                  annee.id(), classe.id(), date, p.demiJournee(), p.debut(), p.fin()),
              auteur);
        }
        continue;
      }
      SemaineType version = versionParClasse.get(classe.id());
      if (version == null) {
        continue;
      }
      for (CoursType c : coursParVersion.getOrDefault(version.getId(), List.of())) {
        CreneauScolaire creneau = creneauParId.get(c.getCreneauId());
        if (c.getJour() != jour || creneau == null) {
          continue;
        }
        journees.inserer(
            Seance.deCours(annee.id(), classe.id(), date, creneau.debut(), creneau.fin(), c),
            auteur);
      }
    }
  }
}
