package sn.ecole.communication.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import sn.ecole.shared.domain.ErreurMetier;
import sn.ecole.shared.domain.TenantAwareEntity;
import sn.ecole.shared.domain.TypeErreur;

/**
 * Réglage des SMS de l'école, une ligne au plus. Sans ligne : désactivés, au plafond par défaut.
 */
@Entity
@Table(name = "reglage_notifications")
public class ReglageNotifications extends TenantAwareEntity {

  public static final int PLAFOND_DEFAUT = 1000;
  public static final int PLAFOND_MAX = 100_000;

  private static final int SEUIL_ALERTE = 80;

  @Column(nullable = false)
  private boolean actif;

  /** Nombre de SMS par mois civil. */
  @Column(name = "plafond_mensuel", nullable = false)
  private int plafondMensuel = PLAFOND_DEFAUT;

  public ReglageNotifications() {}

  public void regler(boolean actif, int plafondMensuel) {
    if (plafondMensuel < 1 || plafondMensuel > PLAFOND_MAX) {
      throw new ErreurMetier(
          "PLAFOND_INVALIDE",
          TypeErreur.INVALIDE,
          "Le plafond est compris entre 1 et 100 000 SMS par mois.");
    }
    this.actif = actif;
    this.plafondMensuel = plafondMensuel;
  }

  /**
   * @param consommes SMS partis depuis le début du mois
   */
  public NiveauPlafond niveau(long consommes) {
    if (consommes >= plafondMensuel) {
      return NiveauPlafond.ATTEINT;
    }
    return consommes * 100 >= (long) plafondMensuel * SEUIL_ALERTE
        ? NiveauPlafond.PROCHE
        : NiveauPlafond.NORMAL;
  }

  public boolean isActif() {
    return actif;
  }

  public int getPlafondMensuel() {
    return plafondMensuel;
  }
}
