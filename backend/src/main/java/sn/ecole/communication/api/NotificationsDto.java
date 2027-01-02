package sn.ecole.communication.api;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import sn.ecole.communication.domain.StatutNotification;
import sn.ecole.communication.domain.TypeNotification;

/**
 * Messages d'une journée. {@code simulation} : rien ne part réellement ; {@code delaiMinutes} :
 * entre l'appel et le message.
 */
public record NotificationsDto(
    LocalDate date, boolean simulation, int delaiMinutes, List<Message> messages) {

  /** {@code finTelephone} : les deux derniers chiffres du numéro utilisé, une fois envoyé. */
  public record Message(
      UUID id,
      TypeNotification type,
      String matricule,
      String eleve,
      String responsable,
      String finTelephone,
      String texte,
      StatutNotification statut,
      Instant envoyeeLe,
      boolean simulee) {

    /** Jamais de nom dans un journal applicatif. */
    @Override
    public String toString() {
      return "Message[" + id + "]";
    }
  }
}
