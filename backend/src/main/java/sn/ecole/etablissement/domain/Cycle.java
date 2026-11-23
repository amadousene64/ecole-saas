package sn.ecole.etablissement.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.LocalTime;
import java.util.Objects;
import sn.ecole.etablissement.CodeCycle;
import sn.ecole.etablissement.ModeAppel;
import sn.ecole.etablissement.ModeNotation;
import sn.ecole.etablissement.TypePeriode;
import sn.ecole.shared.domain.TenantAwareEntity;

/**
 * Cycle d'enseignement et ses paramètres de notation (voir {@code docs/bulletins/}). Les cycles
 * viennent du modèle sénégalais à la création de l'école : on les paramètre, on ne les crée pas.
 */
@Entity
@Table(name = "cycle")
public class Cycle extends TenantAwareEntity {

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, updatable = false, length = 20)
  private CodeCycle code;

  @Column(nullable = false, length = 80)
  private String libelle;

  @Enumerated(EnumType.STRING)
  @Column(name = "type_periode", nullable = false, length = 10)
  private TypePeriode typePeriode;

  @Enumerated(EnumType.STRING)
  @Column(name = "mode_notation", nullable = false, length = 12)
  private ModeNotation modeNotation;

  @Column(name = "base_moyenne", nullable = false)
  private int baseMoyenne;

  /** Appel par demi-journée (élémentaire) ou par séance de l'emploi du temps. */
  @Enumerated(EnumType.STRING)
  @Column(name = "mode_appel", nullable = false, length = 12)
  private ModeAppel modeAppel = ModeAppel.SEANCE;

  /** Heure qui sépare le matin de l'après-midi (appel par demi-journée). */
  @Column(name = "separation_demi_journee", nullable = false)
  private LocalTime separationDemiJournee = SEPARATION_PAR_DEFAUT;

  public static final LocalTime SEPARATION_PAR_DEFAUT = LocalTime.of(13, 0);
  private static final LocalTime SEPARATION_MIN = LocalTime.of(10, 0);
  private static final LocalTime SEPARATION_MAX = LocalTime.of(16, 0);

  protected Cycle() {}

  private Cycle(
      CodeCycle code,
      String libelle,
      TypePeriode typePeriode,
      ModeNotation modeNotation,
      int baseMoyenne) {
    this.code = Objects.requireNonNull(code, "code");
    this.libelle = Verif.exiger(libelle, "Le libellé", 80);
    this.typePeriode = Objects.requireNonNull(typePeriode, "typePeriode");
    this.modeNotation = Objects.requireNonNull(modeNotation, "modeNotation");
    this.baseMoyenne = base(baseMoyenne);
    ReglesNotation.verifier(modeNotation, this.baseMoyenne);
    // Élémentaire : maître unique, pas d'emploi du temps par matière.
    this.modeAppel = code == CodeCycle.ELEMENTAIRE ? ModeAppel.DEMI_JOURNEE : ModeAppel.SEANCE;
  }

  public static Cycle creer(
      CodeCycle code,
      String libelle,
      TypePeriode typePeriode,
      ModeNotation modeNotation,
      int baseMoyenne) {
    return new Cycle(code, libelle, typePeriode, modeNotation, baseMoyenne);
  }

  public void renommer(String libelle) {
    this.libelle = Verif.exiger(libelle, "Le libellé", 80);
  }

  public void parametrer(TypePeriode typePeriode, ModeNotation modeNotation, int baseMoyenne) {
    this.typePeriode = Objects.requireNonNull(typePeriode, "typePeriode");
    this.modeNotation = Objects.requireNonNull(modeNotation, "modeNotation");
    this.baseMoyenne = base(baseMoyenne);
    ReglesNotation.verifier(modeNotation, this.baseMoyenne);
  }

  /**
   * Règle l'appel du cycle. L'heure de séparation du matin et de l'après-midi est comprise entre 10
   * h et 16 h, au quart d'heure.
   */
  public void reglerAppel(ModeAppel mode, LocalTime separation) {
    LocalTime s = Objects.requireNonNullElse(separation, SEPARATION_PAR_DEFAUT);
    if (s.isBefore(SEPARATION_MIN)
        || s.isAfter(SEPARATION_MAX)
        || s.getMinute() % 15 != 0
        || s.getSecond() != 0
        || s.getNano() != 0) {
      throw Verif.invalide(
          "SEPARATION_INVALIDE",
          "Le matin et l'après-midi se séparent entre 10 h et 16 h, au quart d'heure.");
    }
    this.modeAppel = Objects.requireNonNull(mode, "mode");
    this.separationDemiJournee = s;
  }

  public ModeAppel getModeAppel() {
    return modeAppel;
  }

  public LocalTime getSeparationDemiJournee() {
    return separationDemiJournee;
  }

  /** Vrai si les paramètres de notation et de découpage demandés sont ceux déjà en place. */
  public boolean aLesParametres(
      TypePeriode typePeriode, ModeNotation modeNotation, int baseMoyenne) {
    return this.typePeriode == typePeriode
        && this.modeNotation == modeNotation
        && this.baseMoyenne == baseMoyenne;
  }

  /** Base de la moyenne : 10 ou 20 (un niveau peut la surcharger, voir {@link Niveau}). */
  static int base(int valeur) {
    if (valeur != 10 && valeur != 20) {
      throw Verif.invalide("BASE_MOYENNE_INVALIDE", "La base de la moyenne vaut 10 ou 20.");
    }
    return valeur;
  }

  public CodeCycle getCode() {
    return code;
  }

  public String getLibelle() {
    return libelle;
  }

  public TypePeriode getTypePeriode() {
    return typePeriode;
  }

  public ModeNotation getModeNotation() {
    return modeNotation;
  }

  public int getBaseMoyenne() {
    return baseMoyenne;
  }
}
