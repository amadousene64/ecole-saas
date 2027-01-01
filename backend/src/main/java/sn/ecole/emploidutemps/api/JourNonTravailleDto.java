package sn.ecole.emploidutemps.api;

import java.time.LocalDate;
import java.util.UUID;

/** Jour déclaré non travaillé. */
public record JourNonTravailleDto(UUID id, LocalDate date, String motif) {}
