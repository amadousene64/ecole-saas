package sn.ecole.viescolaire.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Objects;
import java.util.UUID;
import sn.ecole.shared.domain.TenantAwareEntity;

/**
 * Appel d'une séance, fait en une fois pour toute la classe. Les présences sont des lignes à part
 * ({@link Presence}) ; chaque correction augmente la version de l'appel.
 */
@Entity
@Table(name = "appel")
public class Appel extends TenantAwareEntity {

  @Column(name = "seance_id", nullable = false, updatable = false)
  private UUID seanceId;

  @Column(name = "annee_id", nullable = false, updatable = false)
  private UUID anneeId;

  @Column(name = "classe_id", nullable = false, updatable = false)
  private UUID classeId;

  @Column(nullable = false, updatable = false)
  private LocalDate date;

  @Column(nullable = false, updatable = false)
  private LocalTime debut;

  @Column(name = "matiere_id", updatable = false)
  private UUID matiereId;

  @Column(length = 30, updatable = false)
  private String groupe;

  @Column(name = "fait_le", nullable = false, updatable = false)
  private Instant faitLe;

  @Column(name = "fait_par", nullable = false, updatable = false)
  private UUID faitPar;

  @Column(name = "cle_idempotence", nullable = false, updatable = false)
  private UUID cleIdempotence;

  @Column(nullable = false)
  private int corrections;

  protected Appel() {}

  /** La séance de l'appel : ses données ne changent plus après sa génération. */
  public record Cours(
      UUID seanceId,
      UUID anneeId,
      UUID classeId,
      LocalDate date,
      LocalTime debut,
      UUID matiereId,
      String groupe) {}

  public static Appel faire(Cours cours, UUID par, UUID cleIdempotence, Instant quand) {
    Appel a = new Appel();
    a.seanceId = Objects.requireNonNull(cours.seanceId());
    a.anneeId = Objects.requireNonNull(cours.anneeId());
    a.classeId = Objects.requireNonNull(cours.classeId());
    a.date = Objects.requireNonNull(cours.date());
    a.debut = Objects.requireNonNull(cours.debut());
    a.matiereId = cours.matiereId();
    a.groupe = cours.groupe();
    a.faitPar = Objects.requireNonNull(par);
    a.cleIdempotence = Objects.requireNonNull(cleIdempotence);
    a.faitLe = Objects.requireNonNull(quand);
    return a;
  }

  /** Une ou plusieurs présences viennent de changer. */
  public void noterCorrection() {
    corrections++;
  }

  /** Cette saisie est la même, rejouée (réseau coupé avant la réponse). */
  public boolean estLaSaisie(UUID cle) {
    return cleIdempotence.equals(cle);
  }

  public UUID getSeanceId() {
    return seanceId;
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

  public UUID getMatiereId() {
    return matiereId;
  }

  public String getGroupe() {
    return groupe;
  }

  public Instant getFaitLe() {
    return faitLe;
  }

  public UUID getFaitPar() {
    return faitPar;
  }

  public int getCorrections() {
    return corrections;
  }
}
