package sn.ecole.communication.application;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Quand un SMS d'absence peut partir : après un délai qui laisse le temps de corriger l'appel, le
 * jour même seulement, jamais entre 21 h et 7 h.
 */
@Component
class ReglesEnvoi {

  private static final LocalTime OUVERTURE = LocalTime.of(7, 0);
  private static final LocalTime FERMETURE = LocalTime.of(21, 0);

  private final Duration delai;
  private final Duration delaiCorrection;
  private final Clock horloge;

  ReglesEnvoi(
      @Value("${ecole.notifications.delai-absence:30m}") Duration delai,
      @Value("${ecole.notifications.delai-correction:2m}") Duration delaiCorrection,
      Clock horloge) {
    this.delai = delai;
    this.delaiCorrection = delaiCorrection;
    this.horloge = horloge;
  }

  Duration delai() {
    return delai;
  }

  /** Court : la famille s'inquiète. Assez pour un doigt qui a glissé. */
  Duration delaiCorrection() {
    return delaiCorrection;
  }

  /** L'absence de ce jour-là peut encore être annoncée maintenant. */
  boolean envoiPossible(LocalDate jour) {
    LocalDateTime maintenant = LocalDateTime.now(horloge);
    LocalTime heure = maintenant.toLocalTime();
    return maintenant.toLocalDate().equals(jour)
        && !heure.isBefore(OUVERTURE)
        && heure.isBefore(FERMETURE);
  }
}
