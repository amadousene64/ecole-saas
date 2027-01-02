package sn.ecole.communication.api;

import sn.ecole.shared.domain.ErreurMetier;
import sn.ecole.shared.domain.TypeErreur;

/** Version lue dans If-Match. */
final class Reponses {

  private Reponses() {}

  /** « "3" » ou « W/"3" » devient 3. */
  static int version(String ifMatch) {
    String brut = ifMatch == null ? "" : ifMatch.strip();
    if (brut.startsWith("W/")) {
      brut = brut.substring(2);
    }
    try {
      return Integer.parseInt(brut.replace("\"", ""));
    } catch (NumberFormatException e) {
      throw new ErreurMetier(
          "IF_MATCH_INVALIDE",
          TypeErreur.INVALIDE,
          "L'en-tête If-Match doit reprendre l'ETag reçu à la lecture.");
    }
  }
}
