package sn.ecole.communication.application;

import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import sn.ecole.communication.domain.Notification;
import sn.ecole.communication.domain.NotificationRepository;
import sn.ecole.communication.domain.StatutNotification;
import sn.ecole.communication.domain.TexteSms;
import sn.ecole.communication.domain.TypeNotification;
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
 * un autre cours, sauf si une correction l'a rassuré entre-temps. École sans SMS activés : rien.
 * Chaque message part ensuite par son propre événement.
 *
 * <p>Idempotent : rejoué, il retrouve les messages déjà préparés (index unique en base).
 */
@Component
class PreparationAbsences implements TraitementOutbox {

  private static final Logger LOG = LoggerFactory.getLogger(PreparationAbsences.class);

  /** Écart entre l'écriture de l'événement et celle des présences, dans la même transaction. */
  private static final Duration MEME_SAISIE = Duration.ofSeconds(5);

  private final AbsencesSignalees absences;
  private final ContactsEleve contacts;
  private final CoordonneesEcole ecole;
  private final NotificationRepository notifications;
  private final OutboxPublisher outbox;
  private final PlafondSms plafond;
  private final ReglesEnvoi regles;

  PreparationAbsences(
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
    return EcouteAppels.ABSENCES_A_ANNONCER;
  }

  @Override
  public void traiter(OutboxEvent evenement) {
    if (!plafond.actif()) {
      return;
    }
    // Une absence ajoutée depuis par une correction attend son propre délai (son événement suit).
    Instant saisie = evenement.getCreeLe().plus(MEME_SAISIE);
    List<Absence> signalees =
        absences.deLAppel(evenement.getIdAgregat()).stream()
            .filter(a -> !a.noteeLe().isAfter(saisie))
            .toList();
    if (signalees.isEmpty()) {
      return;
    }
    if (!regles.envoiPossible(signalees.getFirst().date())) {
      LOG.warn(
          "Appel {} : {} absence(s) non annoncée(s), hors de la journée ou des heures d'envoi",
          evenement.getIdAgregat(),
          signalees.size());
      return;
    }
    Coordonnees signature = ecole.coordonnees().orElse(null);
    if (signature == null) {
      LOG.warn("Absences non annoncées : le profil de l'école n'est pas créé");
      return;
    }
    for (Absence a : signalees) {
      contacts
          .pourNotification(a.inscriptionId())
          .ifPresent(e -> preparer(evenement.getIdAgregat(), a, e, signature));
    }
  }

  private void preparer(UUID appelId, Absence a, EleveANotifier eleve, Coordonnees signature) {
    String texte =
        TexteSms.absence(
            signature.nom(), eleve.prenoms(), eleve.feminin(), a.debut(), signature.telephone());
    Set<String> numeros = new HashSet<>();
    for (Destinataire d : eleve.destinataires()) {
      // Deux fiches au même numéro : un seul message.
      if (d.telephone() == null || !numeros.add(d.telephone())) {
        continue;
      }
      int rang = rang(a, d);
      if (notifications.existsByTypeAndInscriptionIdAndResponsableIdAndDateAndRangAndStatutNotIn(
          TypeNotification.ABSENCE,
          a.inscriptionId(),
          d.responsableId(),
          a.date(),
          rang,
          StatutNotification.SANS_SUITE)) {
        continue;
      }
      Notification n =
          notifications.save(
              Notification.absence(
                  appelId, a.inscriptionId(), d.responsableId(), a.date(), rang, texte));
      outbox.publier("Notification", n.getId(), EnvoiSms.SMS_A_ENVOYER, Map.of());
    }
  }

  /** Déjà rassurée ce jour-là : une nouvelle absence doit être annoncée à la famille. */
  private int rang(Absence a, Destinataire d) {
    return notifications.countByTypeAndInscriptionIdAndResponsableIdAndDateAndStatut(
        TypeNotification.CORRECTION,
        a.inscriptionId(),
        d.responsableId(),
        a.date(),
        StatutNotification.ENVOYEE);
  }
}
