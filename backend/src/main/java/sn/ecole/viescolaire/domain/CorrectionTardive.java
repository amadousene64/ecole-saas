package sn.ecole.viescolaire.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import sn.ecole.shared.domain.ErreurMetier;
import sn.ecole.shared.domain.TenantAwareEntity;
import sn.ecole.shared.domain.TypeErreur;

/** Appel fait ou corrigé par la vie scolaire après la journée : qui, quand et pourquoi. */
@Entity
@Table(name = "correction_tardive")
public class CorrectionTardive extends TenantAwareEntity {

  public static final int MOTIF_MAX = 200;

  @Column(name = "appel_id", nullable = false, updatable = false)
  private UUID appelId;

  @Column(nullable = false, length = MOTIF_MAX, updatable = false)
  private String motif;

  @Column(name = "faite_par", nullable = false, updatable = false)
  private UUID faitePar;

  @Column(name = "faite_le", nullable = false, updatable = false)
  private Instant faiteLe;

  protected CorrectionTardive() {}

  public static CorrectionTardive noter(UUID appelId, String motif, UUID par, Instant quand) {
    CorrectionTardive c = new CorrectionTardive();
    c.appelId = Objects.requireNonNull(appelId);
    c.motif = motif(motif);
    c.faitePar = Objects.requireNonNull(par);
    c.faiteLe = Objects.requireNonNull(quand);
    return c;
  }

  /** Le motif, sans espaces autour ; refusé s'il manque ou s'il est trop long. */
  public static String motif(String saisie) {
    if (saisie == null || saisie.isBlank()) {
      throw new ErreurMetier(
          "MOTIF_REQUIS",
          TypeErreur.INVALIDE,
          "La journée est passée : indiquez le motif de la correction.");
    }
    String propre = saisie.strip();
    if (propre.length() > MOTIF_MAX) {
      throw new ErreurMetier(
          "MOTIF_INVALIDE",
          TypeErreur.INVALIDE,
          "Le motif fait au plus " + MOTIF_MAX + " caractères.");
    }
    return propre;
  }

  public UUID getAppelId() {
    return appelId;
  }

  public String getMotif() {
    return motif;
  }

  public UUID getFaitePar() {
    return faitePar;
  }

  public Instant getFaiteLe() {
    return faiteLe;
  }
}
