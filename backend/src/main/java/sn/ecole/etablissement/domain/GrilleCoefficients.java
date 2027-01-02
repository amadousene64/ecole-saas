package sn.ecole.etablissement.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.util.Objects;
import java.util.UUID;
import sn.ecole.etablissement.ModeNotation;
import sn.ecole.shared.domain.TenantAwareEntity;

/**
 * Poids des matières d'un niveau, et d'une série s'il en a : coefficients (moyen, secondaire) ou
 * barèmes (élémentaire), selon le mode de notation du cycle. Une grille par mode : changer le mode
 * d'un cycle n'efface ni ne réinterprète les valeurs de l'autre.
 *
 * <p>Les lignes sont à part ({@link Coefficient}) ; chaque changement augmente la version.
 */
@Entity
@Table(name = "grille_coefficients")
public class GrilleCoefficients extends TenantAwareEntity {

  @Column(name = "niveau_id", nullable = false, updatable = false)
  private UUID niveauId;

  @Column(name = "serie_id", updatable = false)
  private UUID serieId;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 11, updatable = false)
  private ModeNotation mode;

  @Column(nullable = false)
  private int modifications;

  protected GrilleCoefficients() {}

  /**
   * @param serieId null pour un niveau sans série
   */
  public static GrilleCoefficients creer(UUID niveauId, UUID serieId, ModeNotation mode) {
    GrilleCoefficients g = new GrilleCoefficients();
    g.niveauId = Objects.requireNonNull(niveauId);
    g.serieId = serieId;
    g.mode = Objects.requireNonNull(mode);
    return g;
  }

  /** Une ou plusieurs lignes changent. */
  public void noterModification() {
    modifications++;
  }

  public UUID getNiveauId() {
    return niveauId;
  }

  public UUID getSerieId() {
    return serieId;
  }

  public ModeNotation getMode() {
    return mode;
  }
}
