package sn.ecole.etablissement.api;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import sn.ecole.etablissement.CodeCycle;
import sn.ecole.etablissement.ModeNotation;

/**
 * Coefficients ({@code mode} COEFFICIENT) ou barèmes (BAREME) d'un niveau, et d'une série s'il en
 * a. {@code version} : à renvoyer dans If-Match, -1 tant que rien n'est saisi.
 */
public record GrilleCoefficientsDto(
    UUID niveauId,
    String niveau,
    UUID serieId,
    String serie,
    CodeCycle codeCycle,
    ModeNotation mode,
    int version,
    List<LigneCoefficient> lignes,
    BigDecimal total) {

  /** {@code valeur} absente : matière pas notée à ce niveau. */
  public record LigneCoefficient(
      UUID matiereId,
      String code,
      String libelle,
      String groupe,
      boolean actif,
      BigDecimal valeur) {}
}
