package sn.ecole.emploidutemps.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

/** Journée déclarée non travaillée (aujourd'hui ou plus tard) et son motif. */
public record JourNonTravailleRequete(
    @NotNull LocalDate date, @NotBlank @Size(max = 200) String motif) {}
