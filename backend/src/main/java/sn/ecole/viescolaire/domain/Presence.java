package sn.ecole.viescolaire.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.LocalTime;
import java.util.Objects;
import java.util.UUID;
import sn.ecole.shared.domain.TenantAwareEntity;

/** Un élève (son inscription de l'année) dans un appel. */
@Entity
@Table(name = "presence")
public class Presence extends TenantAwareEntity {

  @Column(name = "appel_id", nullable = false, updatable = false)
  private UUID appelId;

  @Column(name = "inscription_id", nullable = false, updatable = false)
  private UUID inscriptionId;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 11)
  private StatutPresence statut;

  @Column(name = "heure_arrivee")
  private LocalTime heureArrivee;

  protected Presence() {}

  public static Presence de(UUID appelId, UUID inscriptionId, Pointage pointage) {
    Presence p = new Presence();
    p.appelId = Objects.requireNonNull(appelId);
    p.inscriptionId = Objects.requireNonNull(inscriptionId);
    p.pointer(pointage);
    return p;
  }

  /** Vrai si la présence a changé. */
  public boolean corriger(Pointage pointage) {
    if (pointage().equals(pointage)) {
      return false;
    }
    pointer(pointage);
    return true;
  }

  private void pointer(Pointage pointage) {
    this.statut = pointage.statut();
    this.heureArrivee = pointage.heureArrivee();
  }

  public Pointage pointage() {
    return new Pointage(statut, heureArrivee);
  }

  public UUID getAppelId() {
    return appelId;
  }

  public UUID getInscriptionId() {
    return inscriptionId;
  }

  public StatutPresence getStatut() {
    return statut;
  }

  public LocalTime getHeureArrivee() {
    return heureArrivee;
  }
}
