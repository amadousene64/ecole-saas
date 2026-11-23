package sn.ecole.emploidutemps.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Objects;
import java.util.UUID;
import sn.ecole.shared.domain.TenantAwareEntity;

/**
 * Séance datée d'une classe. Mode « séance » : un cours de la semaine type (créneau, matière, salle
 * et groupe facultatifs). Mode « demi-journée » : le matin ou l'après-midi, sans matière.
 *
 * <p>L'enseignant n'est pas recopié : il se lit dans les affectations à la date de la séance, sauf
 * remplaçant désigné. Une séance annulée n'attend aucun appel et ne compte aucune absence.
 */
@Entity
@Table(name = "seance")
public class Seance extends TenantAwareEntity {

  @Column(name = "annee_id", nullable = false, updatable = false)
  private UUID anneeId;

  @Column(name = "classe_id", nullable = false, updatable = false)
  private UUID classeId;

  @Column(nullable = false, updatable = false)
  private LocalDate date;

  @Column(nullable = false, updatable = false)
  private LocalTime debut;

  @Column(nullable = false, updatable = false)
  private LocalTime fin;

  @Column(name = "creneau_id", updatable = false)
  private UUID creneauId;

  @Column(name = "matiere_id", updatable = false)
  private UUID matiereId;

  @Column(name = "salle_id", updatable = false)
  private UUID salleId;

  @Column(length = Regles.GROUPE_MAX, updatable = false)
  private String groupe;

  @Enumerated(EnumType.STRING)
  @Column(name = "demi_journee", length = 10, updatable = false)
  private DemiJournee demiJournee;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 8)
  private StatutSeance statut = StatutSeance.PREVUE;

  @Enumerated(EnumType.STRING)
  @Column(name = "cause_annulation", length = 20)
  private CauseAnnulation causeAnnulation;

  @Column(name = "motif_annulation", length = Regles.MOTIF_MAX)
  private String motifAnnulation;

  @Column(name = "remplacant_id")
  private UUID remplacantId;

  protected Seance() {}

  private static Seance nouvelle(
      UUID anneeId, UUID classeId, LocalDate date, LocalTime debut, LocalTime fin) {
    Seance s = new Seance();
    s.anneeId = Objects.requireNonNull(anneeId);
    s.classeId = Objects.requireNonNull(classeId);
    s.date = Objects.requireNonNull(date);
    s.debut = Objects.requireNonNull(debut);
    s.fin = Objects.requireNonNull(fin);
    if (!fin.isAfter(debut)) {
      throw new IllegalArgumentException("Une séance finit après son début.");
    }
    return s;
  }

  /** Séance d'un cours de la semaine type, aux heures de son créneau. */
  public static Seance deCours(
      UUID anneeId,
      UUID classeId,
      LocalDate date,
      LocalTime debut,
      LocalTime fin,
      CoursType cours) {
    Seance s = nouvelle(anneeId, classeId, date, debut, fin);
    s.creneauId = cours.getCreneauId();
    s.matiereId = cours.getMatiereId();
    s.salleId = cours.getSalleId();
    s.groupe = cours.getGroupe();
    return s;
  }

  /** Demi-journée d'une classe à appel par demi-journée. */
  public static Seance demiJournee(
      UUID anneeId,
      UUID classeId,
      LocalDate date,
      DemiJournee demiJournee,
      LocalTime debut,
      LocalTime fin) {
    Seance s = nouvelle(anneeId, classeId, date, debut, fin);
    s.demiJournee = Objects.requireNonNull(demiJournee);
    return s;
  }

  /**
   * Annule la séance. Une séance déjà annulée ne l'est pas deux fois, sauf pour un jour déclaré non
   * travaillé, qui l'emporte sur toute autre cause.
   */
  public void annuler(CauseAnnulation cause, String motif) {
    Objects.requireNonNull(cause, "cause");
    if (statut == StatutSeance.ANNULEE && cause != CauseAnnulation.JOUR_NON_TRAVAILLE) {
      throw Regles.conflit("SEANCE_DEJA_ANNULEE", "Cette séance est déjà annulée.");
    }
    this.motifAnnulation = Regles.motif(motif);
    this.causeAnnulation = cause;
    this.statut = StatutSeance.ANNULEE;
  }

  /** Rétablit une séance annulée, sauf celles d'un jour déclaré non travaillé. */
  public void retablir() {
    if (statut != StatutSeance.ANNULEE) {
      throw Regles.conflit("SEANCE_NON_ANNULEE", "Cette séance n'est pas annulée.");
    }
    if (causeAnnulation == CauseAnnulation.JOUR_NON_TRAVAILLE) {
      throw Regles.conflit(
          "SEANCE_JOUR_NON_TRAVAILLE",
          "Cette journée est déclarée non travaillée : ses séances restent annulées.");
    }
    this.statut = StatutSeance.PREVUE;
    this.causeAnnulation = null;
    this.motifAnnulation = null;
  }

  public void designerRemplacant(UUID remplacant) {
    if (statut != StatutSeance.PREVUE) {
      throw Regles.conflit(
          "SEANCE_ANNULEE", "Cette séance est annulée : elle n'a pas besoin de remplaçant.");
    }
    this.remplacantId = Objects.requireNonNull(remplacant);
  }

  public void retirerRemplacant() {
    this.remplacantId = null;
  }

  /** Retirée (journée devenue chômée, cours supprimé de la semaine type). */
  public void retirer(Instant quand) {
    marquerSupprime(Objects.requireNonNull(quand));
  }

  /** Même jour de semaine, créneau, matière et groupe que le cours : elle lui correspond encore. */
  public boolean correspondA(CoursType cours) {
    return creneauId != null
        && date.getDayOfWeek() == cours.getJour()
        && creneauId.equals(cours.getCreneauId())
        && matiereId.equals(cours.getMatiereId())
        && Objects.equals(groupe, cours.getGroupe());
  }

  /** Les deux séances ont lieu le même jour à des heures qui se recouvrent. */
  public boolean chevauche(Seance autre) {
    return date.equals(autre.date) && Regles.chevauchent(debut, fin, autre.debut, autre.fin);
  }

  public boolean aCommenceA(LocalDateTime maintenant) {
    return !maintenant.isBefore(date.atTime(debut));
  }

  public boolean estTermineeA(LocalDateTime maintenant) {
    return !maintenant.isBefore(date.atTime(fin));
  }

  public boolean estPrevue() {
    return statut == StatutSeance.PREVUE;
  }

  public UUID getAnneeId() {
    return anneeId;
  }

  public UUID getClasseId() {
    return classeId;
  }

  public LocalDate getDate() {
    return date;
  }

  public LocalTime getDebut() {
    return debut;
  }

  public LocalTime getFin() {
    return fin;
  }

  public UUID getCreneauId() {
    return creneauId;
  }

  public UUID getMatiereId() {
    return matiereId;
  }

  public UUID getSalleId() {
    return salleId;
  }

  public String getGroupe() {
    return groupe;
  }

  public DemiJournee getDemiJournee() {
    return demiJournee;
  }

  public StatutSeance getStatut() {
    return statut;
  }

  public CauseAnnulation getCauseAnnulation() {
    return causeAnnulation;
  }

  public String getMotifAnnulation() {
    return motifAnnulation;
  }

  public UUID getRemplacantId() {
    return remplacantId;
  }
}
