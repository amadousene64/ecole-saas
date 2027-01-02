package sn.ecole.communication.application;

import java.time.Clock;
import java.util.Optional;
import org.springframework.stereotype.Component;
import sn.ecole.communication.application.SmsGateway.Envoi;
import sn.ecole.communication.domain.NiveauPlafond;
import sn.ecole.communication.domain.Notification;
import sn.ecole.communication.domain.NotificationRepository;
import sn.ecole.communication.domain.ReglageNotifications;
import sn.ecole.communication.domain.TypeNotification;
import sn.ecole.inscription.ContactsEleve;
import sn.ecole.inscription.ContactsEleve.Destinataire;
import sn.ecole.shared.application.TraitementOutbox;
import sn.ecole.shared.domain.OutboxEvent;
import sn.ecole.viescolaire.AbsencesSignalees;

/**
 * Envoie un message préparé. L'absence, le téléphone et le droit d'être notifié sont relus
 * maintenant : une correction ou un accès retiré entre-temps annule l'envoi. Une nouvelle tentative
 * trop tardive (nuit, lendemain) l'annule aussi. Plafond du mois atteint : l'absence ne part pas.
 * Idempotent : une notification déjà traitée est ignorée.
 */
@Component
class EnvoiSms implements TraitementOutbox {

  static final String SMS_A_ENVOYER = "SmsAEnvoyer";

  private final NotificationRepository notifications;
  private final AbsencesSignalees absences;
  private final ContactsEleve contacts;
  private final SmsGateway passerelle;
  private final PlafondSms plafond;
  private final ReglesEnvoi regles;
  private final Clock horloge;

  EnvoiSms(
      NotificationRepository notifications,
      AbsencesSignalees absences,
      ContactsEleve contacts,
      SmsGateway passerelle,
      PlafondSms plafond,
      ReglesEnvoi regles,
      Clock horloge) {
    this.notifications = notifications;
    this.absences = absences;
    this.contacts = contacts;
    this.passerelle = passerelle;
    this.plafond = plafond;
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
    // Verrouillé : un autre envoi de l'école attend, et le compte du mois reste juste.
    ReglageNotifications reglage = plafond.verrouiller();
    Optional<String> telephone = telephone(n);
    boolean utile =
        reglage.isActif()
            && telephone.isPresent()
            && regles.envoiPossible(n.getDate())
            && encoreVrai(n);
    if (utile && plafonnee(n, reglage)) {
      n.plafonner();
    } else if (utile) {
      Envoi envoi = passerelle.envoyer(n.getId(), telephone.get(), n.getTexte());
      n.envoyee(horloge.instant(), telephone.get(), envoi.reference(), passerelle.simulation());
    } else {
      n.annuler();
    }
    notifications.save(n);
  }

  /** Toutes les tentatives ont échoué : l'écran le montre. */
  @Override
  public void abandonner(OutboxEvent evenement) {
    notifications
        .findById(evenement.getIdAgregat())
        .filter(Notification::enAttente)
        .ifPresent(this::echec);
  }

  private void echec(Notification n) {
    n.echec();
    notifications.save(n);
  }

  /**
   * Une correction passe toujours : on ne laisse pas une famille inquiète à tort. De même une
   * absence notée après cette correction (rang 1 et plus) : on ne la laisse pas rassurée à tort.
   */
  private boolean plafonnee(Notification n, ReglageNotifications reglage) {
    return n.getType() == TypeNotification.ABSENCE
        && n.getRang() == 0
        && reglage.niveau(plafond.consommes()) == NiveauPlafond.ATTEINT;
  }

  /** L'appel a pu être corrigé, ou la séance annulée, depuis la préparation du message. */
  private boolean encoreVrai(Notification n) {
    if (n.getType() == TypeNotification.CORRECTION) {
      return absences.revenus(n.getAppelId()).stream()
          .anyMatch(r -> r.inscriptionId().equals(n.getInscriptionId()));
    }
    return absences.deLAppel(n.getAppelId()).stream()
        .anyMatch(a -> a.inscriptionId().equals(n.getInscriptionId()));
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
