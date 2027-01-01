package sn.ecole.emploidutemps.api;

import jakarta.validation.constraints.NotNull;
import java.util.UUID;

/** Remplaçant d'une séance : un enseignant de l'école, libre à cette heure-là. */
public record RemplacantRequete(@NotNull UUID remplacantId) {}
