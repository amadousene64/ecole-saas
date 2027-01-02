package sn.ecole.viescolaire.api;

import io.swagger.v3.oas.annotations.Operation;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import sn.ecole.viescolaire.application.SuiviAppelsService;

/** Suivi des appels d'une journée par la vie scolaire. */
@RestController
class SuiviAppelsController {

  private final SuiviAppelsService service;
  private final SuiviAppelsMapper mapper;

  SuiviAppelsController(SuiviAppelsService service, SuiviAppelsMapper mapper) {
    this.service = service;
    this.mapper = mapper;
  }

  @GetMapping(path = "/api/v1/appels", produces = MediaType.APPLICATION_JSON_VALUE)
  @Operation(
      summary =
          "Appels d'une journée (aujourd'hui par défaut) dans le périmètre suivi, et élèves absents"
              + " ou en retard")
  ResponseEntity<SuiviAppelsDto> duJour(
      @RequestParam(name = "date", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
          LocalDate date) {
    return ResponseEntity.ok()
        .cacheControl(CacheControl.noStore())
        .body(mapper.versDto(service.duJour(date)));
  }

  @GetMapping(
      path = "/api/v1/appels/absents/{inscriptionId}/contacts",
      produces = MediaType.APPLICATION_JSON_VALUE)
  @Operation(
      summary = "Responsables à joindre pour un élève absent ou en retard ce jour-là (journalisé)")
  ResponseEntity<List<ContactAbsentDto>> contacts(
      @PathVariable UUID inscriptionId,
      @RequestParam(name = "date", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
          LocalDate date) {
    return Reponses.ok(mapper.versContacts(service.contacts(inscriptionId, date)));
  }
}
