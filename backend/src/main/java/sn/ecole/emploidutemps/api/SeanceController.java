package sn.ecole.emploidutemps.api;

import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import sn.ecole.emploidutemps.application.SeanceService;
import sn.ecole.emploidutemps.application.SeanceService.VueSeance;
import sn.ecole.etablissement.CodeCycle;

/** Séances d'une journée : lecture, annulation, remplaçant, annulation en masse, jour chômé. */
@RestController
class SeanceController {

  private final SeanceService service;
  private final EmploiDuTempsMapper mapper;

  SeanceController(SeanceService service, EmploiDuTempsMapper mapper) {
    this.service = service;
    this.mapper = mapper;
  }

  @GetMapping(path = "/api/v1/seances", produces = MediaType.APPLICATION_JSON_VALUE)
  @Operation(
      summary =
          "Séances d'une journée (aujourd'hui par défaut), dans le périmètre ; filtre par classe"
              + " ou par cycle")
  ResponseEntity<List<SeanceDto>> duJour(
      @RequestParam(name = "date", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
          LocalDate date,
      @RequestParam(name = "classe", required = false) UUID classeId,
      @RequestParam(name = "cycle", required = false) CodeCycle cycle) {
    return Reponses.ok(mapper.versSeances(service.duJour(date, classeId, cycle)));
  }

  @GetMapping(path = "/api/v1/surveillance/seances", produces = MediaType.APPLICATION_JSON_VALUE)
  @Operation(summary = "Séances d'une journée des classes de mes cycles (surveillant)")
  ResponseEntity<List<SeanceDto>> deMesCycles(
      @RequestParam(name = "date", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
          LocalDate date) {
    return Reponses.ok(mapper.versSeances(service.deMesCycles(date)));
  }

  @PostMapping(
      path = "/api/v1/seances/{id}/absence-enseignant",
      produces = MediaType.APPLICATION_JSON_VALUE)
  @Operation(
      summary =
          "Annule une séance du jour pour absence de l'enseignant (surveillant ; If-Match :"
              + " version lue)")
  ResponseEntity<SeanceDto> signalerAbsenceEnseignant(
      @PathVariable UUID id, @RequestHeader("If-Match") String ifMatch) {
    return reponse(service.signalerAbsenceEnseignant(id, Reponses.version(ifMatch)));
  }

  @GetMapping(path = "/api/v1/moi/seances", produces = MediaType.APPLICATION_JSON_VALUE)
  @Operation(summary = "Mes séances d'une journée (enseignant), remplacements compris")
  ResponseEntity<List<SeanceDto>> miennes(
      @RequestParam(name = "date", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
          LocalDate date) {
    return Reponses.ok(mapper.versSeances(service.miennes(date)));
  }

  @PostMapping(
      path = "/api/v1/seances/{id}/annulation",
      consumes = MediaType.APPLICATION_JSON_VALUE,
      produces = MediaType.APPLICATION_JSON_VALUE)
  @Operation(summary = "Annule une séance (motif obligatoire ; If-Match : version lue)")
  ResponseEntity<SeanceDto> annuler(
      @PathVariable UUID id,
      @RequestHeader("If-Match") String ifMatch,
      @Valid @RequestBody AnnulationRequete r) {
    return reponse(service.annuler(id, Reponses.version(ifMatch), r.cause(), r.motif()));
  }

  @DeleteMapping(
      path = "/api/v1/seances/{id}/annulation",
      produces = MediaType.APPLICATION_JSON_VALUE)
  @Operation(summary = "Rétablit une séance annulée qui n'a pas commencé (If-Match : version lue)")
  ResponseEntity<SeanceDto> retablir(
      @PathVariable UUID id, @RequestHeader("If-Match") String ifMatch) {
    return reponse(service.retablir(id, Reponses.version(ifMatch)));
  }

  @PutMapping(
      path = "/api/v1/seances/{id}/remplacant",
      consumes = MediaType.APPLICATION_JSON_VALUE,
      produces = MediaType.APPLICATION_JSON_VALUE)
  @Operation(summary = "Désigne le remplaçant d'une séance (If-Match : version lue)")
  ResponseEntity<SeanceDto> designerRemplacant(
      @PathVariable UUID id,
      @RequestHeader("If-Match") String ifMatch,
      @Valid @RequestBody RemplacantRequete r) {
    return reponse(service.designerRemplacant(id, Reponses.version(ifMatch), r.remplacantId()));
  }

  @DeleteMapping(
      path = "/api/v1/seances/{id}/remplacant",
      produces = MediaType.APPLICATION_JSON_VALUE)
  @Operation(summary = "Retire le remplaçant d'une séance (If-Match : version lue)")
  ResponseEntity<SeanceDto> retirerRemplacant(
      @PathVariable UUID id, @RequestHeader("If-Match") String ifMatch) {
    return reponse(service.retirerRemplacant(id, Reponses.version(ifMatch)));
  }

  @PostMapping(
      path = "/api/v1/seances/annulations",
      consumes = MediaType.APPLICATION_JSON_VALUE,
      produces = MediaType.APPLICATION_JSON_VALUE)
  @Operation(
      summary =
          "Annule les séances prévues d'une journée : école, cycle, enseignant ou classe (grève,"
              + " sortie)")
  NombreDto annulerEnMasse(@Valid @RequestBody AnnulationGroupeeRequete r) {
    return new NombreDto(
        service.annulerEnMasse(
            r.date(), r.portee(), r.cycle(), r.enseignantId(), r.classeId(), r.motif()));
  }

  @GetMapping(path = "/api/v1/jours-non-travailles", produces = MediaType.APPLICATION_JSON_VALUE)
  @Operation(summary = "Jours déclarés non travaillés de l'année en cours")
  ResponseEntity<List<JourNonTravailleDto>> joursNonTravailles() {
    return Reponses.ok(mapper.versJours(service.joursNonTravailles()));
  }

  @PostMapping(
      path = "/api/v1/jours-non-travailles",
      consumes = MediaType.APPLICATION_JSON_VALUE,
      produces = MediaType.APPLICATION_JSON_VALUE)
  @ResponseStatus(HttpStatus.CREATED)
  @Operation(
      summary =
          "Déclare une journée non travaillée (fête décrétée) : toutes ses séances sont annulées")
  NombreDto declarerJourNonTravaille(@Valid @RequestBody JourNonTravailleRequete r) {
    return new NombreDto(service.declarerJourNonTravaille(r.date(), r.motif()));
  }

  private ResponseEntity<SeanceDto> reponse(VueSeance vue) {
    return Reponses.ok(mapper.versDto(vue), vue.seance().getVersion());
  }
}
