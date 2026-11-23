package sn.ecole.emploidutemps.api;

import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import sn.ecole.emploidutemps.application.EmploiDuTempsService;
import sn.ecole.emploidutemps.application.EmploiDuTempsService.SaisieCours;
import sn.ecole.emploidutemps.application.EmploiDuTempsService.VueSemaine;

/** Semaine type d'une classe (versions datées) et semaine de l'enseignant connecté. */
@RestController
class EmploiDuTempsController {

  private final EmploiDuTempsService service;
  private final EmploiDuTempsMapper mapper;

  EmploiDuTempsController(EmploiDuTempsService service, EmploiDuTempsMapper mapper) {
    this.service = service;
    this.mapper = mapper;
  }

  @GetMapping(
      path = "/api/v1/classes/{classeId}/emploi-du-temps",
      produces = MediaType.APPLICATION_JSON_VALUE)
  @Operation(
      summary =
          "Semaine type de la classe à une date (aujourd'hui par défaut) : version en vigueur et"
              + " suivante ; ETag : jeton à renvoyer pour publier")
  ResponseEntity<SemaineTypeDto> lire(
      @PathVariable UUID classeId,
      @RequestParam(name = "date", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
          LocalDate date) {
    VueSemaine vue = service.semaine(classeId, date);
    return Reponses.ok(mapper.versDto(vue), vue.jeton());
  }

  @PutMapping(
      path = "/api/v1/classes/{classeId}/emploi-du-temps",
      consumes = MediaType.APPLICATION_JSON_VALUE,
      produces = MediaType.APPLICATION_JSON_VALUE)
  @Operation(
      summary =
          "Publie une nouvelle version de la semaine type (au plus tôt demain ; If-Match : jeton"
              + " lu)")
  ResponseEntity<SemaineTypeDto> publier(
      @PathVariable UUID classeId,
      @RequestHeader("If-Match") String ifMatch,
      @Valid @RequestBody PublicationRequete r) {
    VueSemaine vue =
        service.publier(
            classeId,
            Reponses.version(ifMatch),
            r.valableDu(),
            r.cours().stream()
                .map(
                    c ->
                        new SaisieCours(
                            c.jour(), c.creneauId(), c.matiereId(), c.salleId(), c.groupe()))
                .toList());
    return Reponses.ok(mapper.versDto(vue), vue.jeton());
  }

  @GetMapping(path = "/api/v1/moi/emploi-du-temps", produces = MediaType.APPLICATION_JSON_VALUE)
  @Operation(summary = "Ma semaine (enseignant) d'après mes affectations à la date")
  ResponseEntity<List<CoursEnseignantDto>> maSemaine(
      @RequestParam(name = "date", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
          LocalDate date) {
    return Reponses.ok(mapper.versCoursEnseignant(service.maSemaine(date)));
  }
}
