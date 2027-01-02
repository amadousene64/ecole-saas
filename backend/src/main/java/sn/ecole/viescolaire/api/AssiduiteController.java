package sn.ecole.viescolaire.api;

import io.swagger.v3.oas.annotations.Operation;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import sn.ecole.viescolaire.application.AssiduiteService;

/** Assiduité d'un élève, pour sa fiche. */
@RestController
class AssiduiteController {

  private final AssiduiteService service;
  private final AssiduiteMapper mapper;

  AssiduiteController(AssiduiteService service, AssiduiteMapper mapper) {
    this.service = service;
    this.mapper = mapper;
  }

  @GetMapping(
      path = "/api/v1/eleves/{eleveId}/assiduite",
      produces = MediaType.APPLICATION_JSON_VALUE)
  @Operation(summary = "Absences et retards d'un élève pour l'année en cours, avec leurs totaux")
  ResponseEntity<AssiduiteDto> deLEleve(@PathVariable UUID eleveId) {
    return ResponseEntity.ok()
        .cacheControl(CacheControl.noStore())
        .body(mapper.versDto(service.deLEleve(eleveId)));
  }
}
