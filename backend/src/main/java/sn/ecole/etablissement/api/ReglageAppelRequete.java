package sn.ecole.etablissement.api;

import jakarta.validation.constraints.NotNull;
import java.time.LocalTime;
import sn.ecole.etablissement.ModeAppel;

/** Mode d'appel d'un cycle ; heure de séparation au format HH:MM (13:00 par défaut). */
public record ReglageAppelRequete(@NotNull ModeAppel modeAppel, LocalTime separationDemiJournee) {}
