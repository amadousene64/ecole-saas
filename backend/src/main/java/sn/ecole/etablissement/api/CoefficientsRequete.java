package sn.ecole.etablissement.api;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * Toute la grille : une matière absente de la liste n'est pas notée. {@code serieId} : obligatoire
 * si le niveau a des séries.
 */
public record CoefficientsRequete(
    UUID serieId, @NotNull @Size(max = 200) List<@Valid @NotNull ValeurSaisie> valeurs) {

  public record ValeurSaisie(@NotNull UUID matiereId, @NotNull BigDecimal valeur) {}
}
