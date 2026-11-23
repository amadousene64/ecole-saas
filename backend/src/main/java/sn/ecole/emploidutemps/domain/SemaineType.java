package sn.ecole.emploidutemps.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;
import sn.ecole.shared.domain.TenantAwareEntity;

/**
 * Version de la semaine type d'une classe : vaut à partir de {@code valableDu}, jusqu'à {@code
 * valableAu} exclu (nulle : jusqu'à nouvel ordre). Une version publiée ne change plus : une
 * modification de l'emploi du temps en publie une nouvelle, qui termine la précédente.
 */
@Entity
@Table(name = "semaine_type")
public class SemaineType extends TenantAwareEntity {

  @Column(name = "annee_id", nullable = false, updatable = false)
  private UUID anneeId;

  @Column(name = "classe_id", nullable = false, updatable = false)
  private UUID classeId;

  @Column(name = "valable_du", nullable = false, updatable = false)
  private LocalDate valableDu;

  @Column(name = "valable_au")
  private LocalDate valableAu;

  protected SemaineType() {}

  public static SemaineType publier(UUID anneeId, UUID classeId, LocalDate valableDu) {
    SemaineType s = new SemaineType();
    s.anneeId = Objects.requireNonNull(anneeId);
    s.classeId = Objects.requireNonNull(classeId);
    s.valableDu = Objects.requireNonNull(valableDu);
    return s;
  }

  /** Remplacée à partir de {@code date} par une nouvelle version. */
  public void terminerAu(LocalDate date) {
    if (!date.isAfter(valableDu)) {
      throw new IllegalArgumentException("Une version se termine après son début.");
    }
    this.valableAu = date;
  }

  /** Remplacée avant d'être entrée en vigueur : retirée (suppression logique). */
  public void retirer(Instant quand) {
    marquerSupprime(Objects.requireNonNull(quand));
  }

  public boolean estEnVigueurLe(LocalDate jour) {
    return !jour.isBefore(valableDu) && (valableAu == null || jour.isBefore(valableAu));
  }

  /** En vigueur au moins un jour à partir de {@code jour} (inclus). */
  public boolean valeEncoreLe(LocalDate jour) {
    return valableAu == null || valableAu.isAfter(jour);
  }

  public UUID getAnneeId() {
    return anneeId;
  }

  public UUID getClasseId() {
    return classeId;
  }

  public LocalDate getValableDu() {
    return valableDu;
  }

  public LocalDate getValableAu() {
    return valableAu;
  }
}
