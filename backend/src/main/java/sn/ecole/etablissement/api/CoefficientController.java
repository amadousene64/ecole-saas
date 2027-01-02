package sn.ecole.etablissement.api;

import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;
import sn.ecole.etablissement.api.CoefficientsRequete.ValeurSaisie;
import sn.ecole.etablissement.application.CoefficientService;
import sn.ecole.etablissement.application.CoefficientService.Grille;
import sn.ecole.shared.domain.ErreurMetier;
import sn.ecole.shared.domain.TypeErreur;

@RestController
class CoefficientController {

  private final CoefficientService service;
  private final CoefficientMapper mapper;

  CoefficientController(CoefficientService service, CoefficientMapper mapper) {
    this.service = service;
    this.mapper = mapper;
  }

  @GetMapping(path = "/api/v1/coefficients", produces = MediaType.APPLICATION_JSON_VALUE)
  @Operation(summary = "Coefficients ou barèmes de chaque niveau et série, saisis ou non")
  List<GrilleCoefficientsDto> lister() {
    return mapper.versDtos(service.lister());
  }

  @PutMapping(
      path = "/api/v1/niveaux/{niveauId}/coefficients",
      consumes = MediaType.APPLICATION_JSON_VALUE,
      produces = MediaType.APPLICATION_JSON_VALUE)
  @Operation(
      summary =
          "Remplace les coefficients ou barèmes d'un niveau et d'une série (directeur, censeur ;"
              + " If-Match : version lue, -1 si rien n'était saisi)")
  ResponseEntity<GrilleCoefficientsDto> definir(
      @PathVariable UUID niveauId,
      @RequestHeader("If-Match") String ifMatch,
      @Valid @RequestBody CoefficientsRequete requete) {
    Grille grille =
        service.definir(
            niveauId, requete.serieId(), Reponses.version(ifMatch), valeurs(requete.valeurs()));
    return Reponses.ok(mapper.versDto(grille), grille.version());
  }

  private static Map<UUID, BigDecimal> valeurs(List<ValeurSaisie> saisies) {
    Map<UUID, BigDecimal> valeurs = new HashMap<>();
    for (ValeurSaisie v : saisies) {
      if (valeurs.put(v.matiereId(), v.valeur()) != null) {
        throw new ErreurMetier(
            "MATIERE_EN_DOUBLE",
            TypeErreur.INVALIDE,
            "Une matière est présente deux fois dans la liste.");
      }
    }
    return valeurs;
  }
}
