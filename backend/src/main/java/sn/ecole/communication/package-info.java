/**
 * Communication avec les familles : prévenir les responsables d'une absence par SMS. Le fil parent
 * et les notifications du navigateur viendront avec les PR suivantes (voir {@code
 * docs/vie-scolaire.md}).
 *
 * <p>Tout part d'un événement de domaine, écrit dans l'outbox et traité par le relais. Un message
 * ne contient que le prénom de l'élève, jamais son nom ni un motif. Le téléphone est relu au moment
 * de l'envoi : il n'est ni recopié dans la notification, ni écrit dans les journaux.
 *
 * <p>API publique du module : aucune pour l'instant.
 */
@ApplicationModule(displayName = "Communication")
package sn.ecole.communication;

import org.springframework.modulith.ApplicationModule;
