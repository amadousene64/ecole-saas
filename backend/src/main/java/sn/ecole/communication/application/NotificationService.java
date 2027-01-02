package sn.ecole.communication.application;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.ecole.communication.domain.Notification;
import sn.ecole.communication.domain.NotificationRepository;
import sn.ecole.inscription.ContactsEleve;
import sn.ecole.inscription.ContactsEleve.Correspondants;
import sn.ecole.inscription.ContactsEleve.Correspondants.NomEleve;
import sn.ecole.inscription.ContactsEleve.Correspondants.NomResponsable;

/** Messages d'une journée, pour le directeur : à qui, quoi, et où en est l'envoi. */
@Service
@Transactional(readOnly = true)
public class NotificationService {

  public record Ligne(Notification notification, NomEleve eleve, NomResponsable responsable) {

    @Override
    public String toString() {
      return "Ligne[***]";
    }
  }

  /** {@code simulation} : rien ne part réellement ; {@code delai} : entre l'appel et le message. */
  public record Journee(LocalDate date, boolean simulation, Duration delai, List<Ligne> lignes) {}

  private final NotificationRepository notifications;
  private final ContactsEleve contacts;
  private final SmsGateway passerelle;
  private final ReglesEnvoi regles;
  private final Clock horloge;

  NotificationService(
      NotificationRepository notifications,
      ContactsEleve contacts,
      SmsGateway passerelle,
      ReglesEnvoi regles,
      Clock horloge) {
    this.notifications = notifications;
    this.contacts = contacts;
    this.passerelle = passerelle;
    this.regles = regles;
    this.horloge = horloge;
  }

  /** Aujourd'hui par défaut, du plus récent au plus ancien. */
  @PreAuthorize(Droits.DIRECTION)
  public Journee duJour(LocalDate date) {
    LocalDate jour = date != null ? date : LocalDate.now(horloge);
    List<Notification> liste = notifications.findByDateOrderByCreeLeDesc(jour);
    Correspondants noms =
        contacts.correspondants(
            liste.stream().map(Notification::getInscriptionId).distinct().toList(),
            liste.stream().map(Notification::getResponsableId).distinct().toList());
    return new Journee(
        jour,
        passerelle.simulation(),
        regles.delai(),
        liste.stream().map(n -> ligne(n, noms)).toList());
  }

  private static Ligne ligne(Notification n, Correspondants noms) {
    return new Ligne(
        n, noms.eleves().get(n.getInscriptionId()), noms.responsables().get(n.getResponsableId()));
  }
}
