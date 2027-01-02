package sn.ecole.etablissement.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import sn.ecole.etablissement.ModeNotation;
import sn.ecole.shared.domain.TenantAwareEntity;

/**
 * Poids d'une matière dans une grille : son coefficient, ou son barème (la note maximale). Une
 * matière sans ligne n'est pas notée à ce niveau.
 */
@Entity
@Table(name = "coefficient")
public class Coefficient extends TenantAwareEntity {

  static final BigDecimal COEFFICIENT_MAX = BigDecimal.valueOf(20);
  static final BigDecimal BAREME_MAX = BigDecimal.valueOf(500);

  @Column(name = "grille_id", nullable = false, updatable = false)
  private UUID grilleId;

  @Column(name = "matiere_id", nullable = false, updatable = false)
  private UUID matiereId;

  @Column(nullable = false, precision = 5, scale = 2)
  private BigDecimal valeur;

  protected Coefficient() {}

  public static Coefficient creer(UUID grilleId, UUID matiereId, BigDecimal valeur) {
    Coefficient c = new Coefficient();
    c.grilleId = Objects.requireNonNull(grilleId);
    c.matiereId = Objects.requireNonNull(matiereId);
    c.valeur = Objects.requireNonNull(valeur);
    return c;
  }

  /** Une valeur acceptable pour ce mode, à deux décimales au plus. */
  public static BigDecimal valider(BigDecimal valeur, ModeNotation mode) {
    BigDecimal max = mode == ModeNotation.BAREME ? BAREME_MAX : COEFFICIENT_MAX;
    if (valeur == null
        || valeur.signum() <= 0
        || valeur.compareTo(max) > 0
        || valeur.stripTrailingZeros().scale() > 2) {
      throw Verif.invalide(
          "COEFFICIENT_INVALIDE",
          (mode == ModeNotation.BAREME ? "Un barème" : "Un coefficient")
              + " est plus grand que 0, au plus "
              + max
              + ", avec deux décimales au plus. Laissez vide une matière qui n'est pas notée.");
    }
    return valeur;
  }

  /** Vrai si la valeur a changé. */
  public boolean changer(BigDecimal nouvelle) {
    if (valeur.compareTo(nouvelle) == 0) {
      return false;
    }
    this.valeur = nouvelle;
    return true;
  }

  public void supprimer(Instant quand) {
    marquerSupprime(Objects.requireNonNull(quand));
  }

  public UUID getGrilleId() {
    return grilleId;
  }

  public UUID getMatiereId() {
    return matiereId;
  }

  public BigDecimal getValeur() {
    return valeur;
  }
}
