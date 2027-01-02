package sn.ecole.viescolaire.api;

import java.util.List;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import sn.ecole.shared.domain.ErreurMetier;
import sn.ecole.shared.domain.TypeErreur;

/** Réponses jamais mises en cache (noms et photos d'élèves), et version lue dans If-Match. */
final class Reponses {

  private Reponses() {}

  static <T> ResponseEntity<List<T>> ok(List<T> corps) {
    return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(corps);
  }

  /** L'ETag (version de l'appel) n'existe qu'une fois l'appel fait. */
  static ResponseEntity<AppelDto> ok(AppelDto corps) {
    ResponseEntity.BodyBuilder reponse = ResponseEntity.ok().cacheControl(CacheControl.noStore());
    if (corps.version() != null) {
      reponse.eTag("\"" + corps.version() + "\"");
    }
    return reponse.body(corps);
  }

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
