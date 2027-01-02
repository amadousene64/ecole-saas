package sn.ecole.communication.application;

import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;
import sn.ecole.communication.domain.Notification;
import sn.ecole.communication.domain.NotificationRepository;
import sn.ecole.communication.domain.TexteSms;
import sn.ecole.etablissement.CoordonneesEcole;
import sn.ecole.etablissement.CoordonneesEcole.Coordonnees;
import sn.ecole.inscription.ContactsEleve;
import sn.ecole.inscription.ContactsEleve.Destinataire;
import sn.ecole.inscription.ContactsEleve.EleveANotifier;
import sn.ecole.shared.application.OutboxPublisher;
import sn.ecole.shared.application.TraitementOutbox;
import sn.ecole.shared.domain.OutboxEvent;
import sn.ecole.viescolaire.AbsencesSignalees;
import sn.ecole.viescolaire.AbsencesSignalees.Absence;

/**
 * Après le délai : relit l'appel tel qu'il est maintenant, et prépare un message par responsable à
 * notifier de chaque élève encore absent. Déjà prévenu ce jour-là : rien de plus, même s'il manque
 * un autre cours. Chaque message part ensuite par son propre événement.
 *
 * <p>Idempotent : rejoué, il retrouve les messages déjà préparés (index unique en base).
 */
@Component
class PreparationAbsences implements TraitementOutbox {

  private final AbsencesSignalees absences;
  private final ContactsEleve contacts;
  private final CoordonneesEcole ecole;
  private final NotificationRepository notifications;
  private final OutboxPublisher outbox;
  private final ReglesEnvoi regles;

  PreparationAbsences(
      AbsencesSignalees absences,
      ContactsEleve contacts,
      CoordonneesEcole ecole,
      NotificationRepository notifications,
      OutboxPublisher outbox,
      ReglesEnvoi regles) {
    this.absences = absences;
    this.contacts = contacts;
    this.ecole = ecole;
    this.notifications = notifications;
    this.outbox = outbox;
    this.regles = regles;
  }

  @Override
  public String typeEvenement() {
    return EcouteAppels.ABSENCES_A_ANNONCER;
  }

  @Override
  public void traiter(OutboxEvent evenement) {
    List<Absence> signalees =
        absences.deLAppel(evenement.getIdAgregat()).stream()
            .filter(a -> regles.envoiPossible(a.date()))
            .toList();
    if (signalees.isEmpty()) {
      return;
    }
    Coordonnees signature = ecole.coordonnees().orElse(null);
    if (signature == null) {
      return;
    }
    for (Absence a : signalees) {
      contacts.pourNotification(a.inscriptionId()).ifPresent(e -> preparer(a, e, signature));
    }
  }

  private void preparer(Absence a, EleveANotifier eleve, Coordonnees signature) {
    String texte =
        TexteSms.absence(
            signature.nom(), eleve.prenoms(), eleve.feminin(), a.debut(), signature.telephone());
    for (Destinataire d : eleve.destinataires()) {
      if (d.telephone() == null
          || notifications.existsByInscriptionIdAndResponsableIdAndDate(
              a.inscriptionId(), d.responsableId(), a.date())) {
        continue;
      }
      Notification n =
          notifications.save(
              Notification.absence(a.inscriptionId(), d.responsableId(), a.date(), texte));
      outbox.publier("Notification", n.getId(), EnvoiSms.SMS_A_ENVOYER, Map.of());
    }
  }
}
