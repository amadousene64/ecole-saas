package sn.ecole.communication.application;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;
import sn.ecole.communication.domain.Notification;
import sn.ecole.communication.domain.NotificationRepository;
import sn.ecole.communication.domain.StatutNotification;
import sn.ecole.communication.domain.TexteSms;
import sn.ecole.communication.domain.TypeNotification;
import sn.ecole.etablissement.CoordonneesEcole;
import sn.ecole.etablissement.CoordonneesEcole.Coordonnees;
import sn.ecole.inscription.ContactsEleve;
import sn.ecole.inscription.ContactsEleve.EleveANotifier;
import sn.ecole.shared.application.OutboxPublisher;
import sn.ecole.shared.application.TraitementOutbox;
import sn.ecole.shared.domain.OutboxEvent;
import sn.ecole.viescolaire.AbsencesSignalees;
import sn.ecole.viescolaire.AbsencesSignalees.Retour;

/**
 * Un élève annoncé absent est finalement présent ou arrivé : prévient les mêmes responsables, une
 * fois par annonce. S'il manque encore à un autre cours du jour, rien : le message rassurerait à
 * tort. Une séance annulée ne rassure pas non plus : personne n'y a vu l'élève.
 */
@Component
class PreparationCorrections implements TraitementOutbox {

  private final AbsencesSignalees absences;
  private final ContactsEleve contacts;
  private final CoordonneesEcole ecole;
  private final NotificationRepository notifications;
  private final OutboxPublisher outbox;
  private final PlafondSms plafond;
  private final ReglesEnvoi regles;

  PreparationCorrections(
      AbsencesSignalees absences,
      ContactsEleve contacts,
      CoordonneesEcole ecole,
      NotificationRepository notifications,
      OutboxPublisher outbox,
      PlafondSms plafond,
      ReglesEnvoi regles) {
    this.absences = absences;
    this.contacts = contacts;
    this.ecole = ecole;
    this.notifications = notifications;
    this.outbox = outbox;
    this.plafond = plafond;
    this.regles = regles;
  }

  @Override
  public String typeEvenement() {
    return EcouteAppels.CORRECTIONS_A_ANNONCER;
  }

  @Override
  public void traiter(OutboxEvent evenement) {
    if (!plafond.actif()) {
      return;
    }
    Map<UUID, Retour> revenus =
        absences.revenus(evenement.getIdAgregat()).stream()
            .filter(r -> regles.envoiPossible(r.date()))
            .collect(Collectors.toMap(Retour::inscriptionId, Function.identity()));
    Coordonnees signature = ecole.coordonnees().orElse(null);
    if (revenus.isEmpty() || signature == null) {
      return;
    }
    List<Notification> annoncees =
        notifications.findByTypeAndStatutAndDateAndInscriptionIdIn(
            TypeNotification.ABSENCE,
            StatutNotification.ENVOYEE,
            revenus.values().iterator().next().date(),
            revenus.keySet());
    for (Notification annoncee : annoncees) {
      Retour retour = revenus.get(annoncee.getInscriptionId());
      // Pas dans ce groupe : ne corrige que l'absence annoncée pour ce cours-là.
      boolean concerne =
          !retour.horsGroupe() || annoncee.getAppelId().equals(evenement.getIdAgregat());
      if (concerne && !dejaCorrigee(annoncee)) {
        contacts
            .pourNotification(annoncee.getInscriptionId())
            .ifPresent(e -> preparer(evenement.getIdAgregat(), annoncee, retour, e, signature));
      }
    }
  }

  private boolean dejaCorrigee(Notification annoncee) {
    return notifications.existsByTypeAndInscriptionIdAndResponsableIdAndDateAndRangAndStatutNotIn(
        TypeNotification.CORRECTION,
        annoncee.getInscriptionId(),
        annoncee.getResponsableId(),
        annoncee.getDate(),
        annoncee.getRang(),
        StatutNotification.SANS_SUITE);
  }

  private void preparer(
      UUID appelId, Notification annoncee, Retour r, EleveANotifier eleve, Coordonnees signature) {
    String texte =
        r.horsGroupe()
            ? TexteSms.pasDeCours(
                signature.nom(), eleve.prenoms(), r.debut(), signature.telephone())
            : TexteSms.correction(
                signature.nom(),
                eleve.prenoms(),
                eleve.feminin(),
                r.debut(),
                r.arrivee(),
                signature.telephone());
    Notification n = notifications.save(Notification.correction(annoncee, appelId, texte));
    outbox.publier("Notification", n.getId(), EnvoiSms.SMS_A_ENVOYER, Map.of());
  }
}
