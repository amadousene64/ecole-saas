package sn.ecole.viescolaire.domain;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;

/**
 * Quand l'appel d'une séance peut se faire : de 10 minutes avant le début à la fin de la journée.
 * Il est signalé en retard 15 minutes après le début. L'enseignant le corrige jusqu'à la fin de la
 * même journée ; la vie scolaire le fait ou le corrige aussi les jours suivants, avec un motif.
 */
public record FenetreAppel(LocalDate date, LocalTime debut) {

  public static final Duration AVANCE = Duration.ofMinutes(10);
  public static final Duration TOLERANCE = Duration.ofMinutes(15);

  public EtatAppel etat(boolean prevue, boolean fait, LocalDateTime maintenant) {
    if (!prevue) {
      return EtatAppel.ANNULE;
    }
    if (fait) {
      return EtatAppel.FAIT;
    }
    LocalDateTime commence = date.atTime(debut);
    if (maintenant.isBefore(commence.minus(AVANCE))) {
      return EtatAppel.PAS_OUVERT;
    }
    if (maintenant.toLocalDate().isAfter(date)) {
      return EtatAppel.NON_FAIT;
    }
    return maintenant.isBefore(commence.plus(TOLERANCE)) ? EtatAppel.A_FAIRE : EtatAppel.EN_RETARD;
  }

  /**
   * Heure d'arrivée la plus tardive acceptée pour un retard : la fin de la séance, ou maintenant si
   * elle n'est pas finie. Dix minutes de marge : l'horloge du téléphone peut avancer.
   */
  public LocalTime derniereArrivee(LocalTime fin, LocalDateTime maintenant) {
    LocalDateTime limite = maintenant.plus(AVANCE);
    if (!limite.isBefore(date.atTime(fin))) {
      return fin;
    }
    LocalTime heure = limite.toLocalTime().truncatedTo(ChronoUnit.MINUTES);
    return heure.isBefore(debut) ? debut : heure;
  }

  /**
   * L'appel peut se faire ou se corriger maintenant.
   *
   * @param vieScolaire la journée passée reste ouverte à la vie scolaire
   */
  public boolean ouverte(EtatAppel etat, LocalDateTime maintenant, boolean vieScolaire) {
    return switch (etat) {
      case A_FAIRE, EN_RETARD -> true;
      case FAIT -> vieScolaire || !passee(maintenant);
      case NON_FAIT -> vieScolaire;
      case ANNULE, PAS_OUVERT -> false;
    };
  }

  /** La journée de la séance est terminée : un changement demande un motif. */
  public boolean passee(LocalDateTime maintenant) {
    return maintenant.toLocalDate().isAfter(date);
  }
}
