package sn.ecole.communication.application;

import java.time.Clock;
import java.util.Optional;
import org.springframework.stereotype.Component;
import sn.ecole.communication.application.SmsGateway.Envoi;
import sn.ecole.communication.domain.Notification;
import sn.ecole.communication.domain.NotificationRepository;
import sn.ecole.inscription.ContactsEleve;
import sn.ecole.inscription.ContactsEleve.Destinataire;
import sn.ecole.shared.application.TraitementOutbox;
import sn.ecole.shared.domain.OutboxEvent;

/**
 * Envoie un message préparé. Le téléphone et le droit d'être notifié sont relus maintenant : un
 * accès retiré entre-temps annule l'envoi. Une nouvelle tentative trop tardive (nuit, lendemain)
 * l'annule aussi. Idempotent : une notification déjà traitée est ignorée.
 */
@Component
class EnvoiSms implements TraitementOutbox {

  static final String SMS_A_ENVOYER = "SmsAEnvoyer";

  private final NotificationRepository notifications;
  private final ContactsEleve contacts;
  private final SmsGateway passerelle;
  private final ReglesEnvoi regles;
  private final Clock horloge;

  EnvoiSms(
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

  @Override
  public String typeEvenement() {
    return SMS_A_ENVOYER;
  }

  @Override
  public void traiter(OutboxEvent evenement) {
    Notification n = notifications.findById(evenement.getIdAgregat()).orElse(null);
    if (n == null || !n.enAttente()) {
      return;
    }
    Optional<String> telephone = telephone(n);
    if (telephone.isPresent() && regles.envoiPossible(n.getDate())) {
      Envoi envoi = passerelle.envoyer(n.getId(), telephone.get(), n.getTexte());
      n.envoyee(horloge.instant(), envoi.reference(), passerelle.simulation());
    } else {
      n.annuler();
    }
    notifications.save(n);
  }

  private Optional<String> telephone(Notification n) {
    return contacts.pourNotification(n.getInscriptionId()).stream()
        .flatMap(e -> e.destinataires().stream())
        .filter(d -> d.responsableId().equals(n.getResponsableId()))
        .map(Destinataire::telephone)
        .filter(t -> t != null)
        .findFirst();
  }
}
