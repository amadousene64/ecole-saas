package sn.ecole.emploidutemps.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.DayOfWeek;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import sn.ecole.shared.domain.TenantAwareEntity;

/**
 * Cours d'une version de la semaine type : un jour, un créneau de la grille du cycle de la classe,
 * une matière, une salle facultative (sinon celle de la classe) et un groupe facultatif
 * (demi-groupe ; nul : toute la classe).
 */
@Entity
@Table(name = "cours_type")
public class CoursType extends TenantAwareEntity {

  @Column(name = "semaine_type_id", nullable = false, updatable = false)
  private UUID semaineTypeId;

  /** 1 = lundi … 7 = dimanche. */
  @Column(nullable = false, updatable = false)
  private short jour;

  @Column(name = "creneau_id", nullable = false, updatable = false)
  private UUID creneauId;

  @Column(name = "matiere_id", nullable = false, updatable = false)
  private UUID matiereId;

  @Column(name = "salle_id", updatable = false)
  private UUID salleId;

  @Column(length = Regles.GROUPE_MAX, updatable = false)
  private String groupe;

  protected CoursType() {}

  public static CoursType creer(
      UUID semaineTypeId,
      DayOfWeek jour,
      UUID creneauId,
      UUID matiereId,
      UUID salleId,
      String groupe) {
    CoursType c = new CoursType();
    c.semaineTypeId = Objects.requireNonNull(semaineTypeId);
    c.jour = (short) Objects.requireNonNull(jour, "jour").getValue();
    c.creneauId = Objects.requireNonNull(creneauId, "creneauId");
    c.matiereId = Objects.requireNonNull(matiereId, "matiereId");
    c.salleId = salleId;
    c.groupe = Regles.groupe(groupe);
    return c;
  }

  /**
   * Refusé avec l'autre cours d'une même classe : même jour, même créneau, et l'un concerne toute
   * la classe ou les deux ont le même groupe.
   */
  public boolean occupeLaMemePlace(CoursType autre) {
    return jour == autre.jour
        && creneauId.equals(autre.creneauId)
        && !Regles.groupesCompatibles(groupe, autre.groupe);
  }

  public void retirer(Instant quand) {
    marquerSupprime(Objects.requireNonNull(quand));
  }

  public UUID getSemaineTypeId() {
    return semaineTypeId;
  }

  public DayOfWeek getJour() {
    return DayOfWeek.of(jour);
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
}
