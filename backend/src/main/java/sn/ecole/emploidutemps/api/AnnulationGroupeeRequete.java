package sn.ecole.emploidutemps.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.UUID;
import sn.ecole.emploidutemps.application.SeanceService.Portee;
import sn.ecole.etablissement.CodeCycle;

/**
 * Annulation des séances prévues d'une journée (aujourd'hui ou plus tard) : toute l'école, un cycle
 * ({@code cycle}), un enseignant ({@code enseignantId}) ou une classe ({@code classeId}).
 */
public record AnnulationGroupeeRequete(
    @NotNull LocalDate date,
    @NotNull Portee portee,
    CodeCycle cycle,
    UUID enseignantId,
    UUID classeId,
    @NotBlank @Size(max = 200) String motif) {}
