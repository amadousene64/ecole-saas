package sn.ecole.communication.api;

import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import sn.ecole.communication.application.NotificationService;
import sn.ecole.communication.application.ReglageNotificationsService;
import sn.ecole.communication.application.ReglageNotificationsService.VueReglage;

/** Messages envoyés aux familles. */
@RestController
class NotificationController {

  private final NotificationService service;
  private final ReglageNotificationsService reglages;
  private final NotificationMapper mapper;

  NotificationController(
      NotificationService service,
      ReglageNotificationsService reglages,
      NotificationMapper mapper) {
    this.service = service;
    this.reglages = reglages;
    this.mapper = mapper;
  }

  @GetMapping(path = "/api/v1/notifications", produces = MediaType.APPLICATION_JSON_VALUE)
  @Operation(
      summary = "Messages d'absence d'une journée (aujourd'hui par défaut), pour le directeur")
  ResponseEntity<NotificationsDto> duJour(
      @RequestParam(name = "date", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
          LocalDate date) {
    return ResponseEntity.ok()
        .cacheControl(CacheControl.noStore())
        .body(mapper.versDto(service.duJour(date)));
  }

  @GetMapping(path = "/api/v1/notifications/reglages", produces = MediaType.APPLICATION_JSON_VALUE)
  @Operation(summary = "Activation, plafond et consommation des SMS de l'école")
  ResponseEntity<ReglagesNotificationsDto> reglages() {
    return reponse(reglages.lire());
  }

  @PutMapping(
      path = "/api/v1/notifications/reglages",
      consumes = MediaType.APPLICATION_JSON_VALUE,
      produces = MediaType.APPLICATION_JSON_VALUE)
  @Operation(summary = "Active ou désactive les SMS et fixe le plafond mensuel (If-Match)")
  ResponseEntity<ReglagesNotificationsDto> regler(
      @RequestHeader("If-Match") String ifMatch,
      @Valid @RequestBody ReglagesNotificationsRequete r) {
    return reponse(reglages.regler(Reponses.version(ifMatch), r.actif(), r.plafondMensuel()));
  }

  private ResponseEntity<ReglagesNotificationsDto> reponse(VueReglage vue) {
    return ResponseEntity.ok()
        .cacheControl(CacheControl.noStore())
        .eTag("\"" + vue.version() + "\"")
        .body(mapper.versDto(vue));
  }
}
