package sn.ecole.viescolaire.api;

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
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import sn.ecole.viescolaire.application.AppelService;

/** Appel d'une séance, par l'enseignant qui la fait ou par la vie scolaire. */
@RestController
class AppelController {

  private final AppelService service;
  private final AppelMapper mapper;

  AppelController(AppelService service, AppelMapper mapper) {
    this.service = service;
    this.mapper = mapper;
  }

  @GetMapping(path = "/api/v1/moi/appels", produces = MediaType.APPLICATION_JSON_VALUE)
  @Operation(summary = "État de l'appel de chacune de mes séances d'une journée (enseignant)")
  ResponseEntity<List<ResumeAppelDto>> miens(
      @RequestParam(name = "date", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
          LocalDate date) {
    return Reponses.ok(mapper.versResumes(service.miens(date)));
  }

  @GetMapping(path = "/api/v1/seances/{id}/appel", produces = MediaType.APPLICATION_JSON_VALUE)
  @Operation(
      summary =
          "Feuille d'appel d'une séance que je fais ou que je suis : la classe, le statut de"
              + " chacun")
  ResponseEntity<AppelDto> feuille(@PathVariable UUID id) {
    return Reponses.ok(mapper.versDto(service.feuille(id)));
  }

  @PostMapping(
      path = "/api/v1/seances/{id}/appel",
      consumes = MediaType.APPLICATION_JSON_VALUE,
      produces = MediaType.APPLICATION_JSON_VALUE)
  @Operation(
      summary =
          "Fait l'appel, une ligne par élève (Idempotency-Key : la même saisie rejouée ne change"
              + " rien)")
  ResponseEntity<AppelDto> faire(
      @PathVariable UUID id,
      @RequestHeader("Idempotency-Key") UUID cle,
      @Valid @RequestBody AppelRequete r) {
    return Reponses.ok(
        mapper.versDto(service.faire(id, cle, mapper.versSaisies(r.presences()), r.motif())));
  }

  @PutMapping(
      path = "/api/v1/seances/{id}/appel",
      consumes = MediaType.APPLICATION_JSON_VALUE,
      produces = MediaType.APPLICATION_JSON_VALUE)
  @Operation(
      summary =
          "Corrige l'appel ; après la journée, vie scolaire seulement et avec un motif (If-Match)")
  ResponseEntity<AppelDto> corriger(
      @PathVariable UUID id,
      @RequestHeader("If-Match") String ifMatch,
      @Valid @RequestBody AppelRequete r) {
    return Reponses.ok(
        mapper.versDto(
            service.corriger(
                id, Reponses.version(ifMatch), mapper.versSaisies(r.presences()), r.motif())));
  }
}
