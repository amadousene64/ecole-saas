package sn.ecole.communication.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;
import sn.ecole.shared.domain.TenantAwareEntity;

/**
 * SMS d'absence pour un responsable : un seul par élève, par responsable et par jour. Le téléphone
 * n'y est pas recopié.
 */
@Entity
@Table(name = "notification")
public class Notification extends TenantAwareEntity {

  @Column(name = "inscription_id", nullable = false, updatable = false)
  private UUID inscriptionId;

  @Column(name = "responsable_id", nullable = false, updatable = false)
  private UUID responsableId;

  @Column(nullable = false, updatable = false)
  private LocalDate date;

  @Column(nullable = false, length = TexteSms.LONGUEUR_MAX, updatable = false)
  private String texte;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 10)
  private StatutNotification statut = StatutNotification.EN_ATTENTE;

  @Column(name = "envoyee_le")
  private Instant envoyeeLe;

  @Column(nullable = false)
  private boolean simulee;

  /** Identifiant donné par l'opérateur. */
  @Column(length = 120)
  private String reference;

  protected Notification() {}

  public static Notification absence(
      UUID inscriptionId, UUID responsableId, LocalDate date, String texte) {
    Notification n = new Notification();
    n.inscriptionId = Objects.requireNonNull(inscriptionId);
    n.responsableId = Objects.requireNonNull(responsableId);
    n.date = Objects.requireNonNull(date);
    n.texte = Objects.requireNonNull(texte);
    return n;
  }

  public void envoyee(Instant quand, String reference, boolean simulee) {
    exigerEnAttente();
    this.statut = StatutNotification.ENVOYEE;
    this.envoyeeLe = Objects.requireNonNull(quand);
    this.reference = reference;
    this.simulee = simulee;
  }

  public void annuler() {
    exigerEnAttente();
    this.statut = StatutNotification.ANNULEE;
  }

  private void exigerEnAttente() {
    if (!enAttente()) {
      throw new IllegalStateException("Notification déjà traitée.");
    }
  }

  public boolean enAttente() {
    return statut == StatutNotification.EN_ATTENTE;
  }

  public UUID getInscriptionId() {
    return inscriptionId;
  }

  public UUID getResponsableId() {
    return responsableId;
  }

  public LocalDate getDate() {
    return date;
  }

  public String getTexte() {
    return texte;
  }

  public StatutNotification getStatut() {
    return statut;
  }

  public Instant getEnvoyeeLe() {
    return envoyeeLe;
  }

  public boolean isSimulee() {
    return simulee;
  }

  public String getReference() {
    return reference;
  }
}
