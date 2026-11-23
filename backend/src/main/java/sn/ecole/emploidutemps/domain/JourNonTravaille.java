package sn.ecole.emploidutemps.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.util.Objects;
import sn.ecole.shared.domain.TenantAwareEntity;

/**
 * Jour déclaré non travaillé (fête décrétée au dernier moment) : toutes ses séances sont annulées
 * et aucune n'y est plus générée.
 */
@Entity
@Table(name = "jour_non_travaille")
public class JourNonTravaille extends TenantAwareEntity {

  @Column(nullable = false, updatable = false)
  private LocalDate date;

  @Column(nullable = false, length = Regles.MOTIF_MAX)
  private String motif;

  protected JourNonTravaille() {}

  public static JourNonTravaille declarer(LocalDate date, String motif) {
    JourNonTravaille j = new JourNonTravaille();
    j.date = Objects.requireNonNull(date);
    j.motif = Regles.motif(motif);
    return j;
  }

  public LocalDate getDate() {
    return date;
  }

  public String getMotif() {
    return motif;
  }
}
