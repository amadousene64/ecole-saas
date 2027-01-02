package sn.ecole.viescolaire.api;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;
import sn.ecole.viescolaire.domain.StatutPresence;

/**
 * Statut de chaque élève de la feuille d'appel, présents compris. {@code motif} : obligatoire quand
 * la journée est passée (vie scolaire), ignoré sinon.
 */
public record AppelRequete(
    @NotNull @Size(max = 200) List<@Valid @NotNull PresenceSaisie> presences,
    @Size(max = 200) String motif) {

  /** Jamais le motif (texte libre) dans un journal applicatif. */
  @Override
  public String toString() {
    return "AppelRequete[***]";
  }

  /** {@code heureArrivee} : obligatoire pour un retard, ignorée sinon. */
  public record PresenceSaisie(
      @NotNull UUID inscriptionId, @NotNull StatutPresence statut, LocalTime heureArrivee) {}
}
