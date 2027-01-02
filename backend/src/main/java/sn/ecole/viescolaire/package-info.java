/**
 * Vie scolaire : appel de chaque séance et présence des élèves (présent, absent, en retard). Les
 * billets, les justificatifs et les notifications viendront avec les PR suivantes (voir {@code
 * docs/vie-scolaire.md}).
 *
 * <p>Données de mineurs : l'enseignant ne voit que le nom et la photo des élèves de ses propres
 * séances, jamais un contact ni un motif. La vie scolaire lit les contacts d'un élève signalé, un
 * par un, et chaque lecture est journalisée. L'assiduité d'un élève est lue par la direction et le
 * censeur. Aucun nom n'est écrit dans les journaux.
 *
 * <p>API publique du module : les types de ce package, pour prévenir les familles (module
 * communication). Tout le reste est interne.
 */
@ApplicationModule(displayName = "Vie scolaire")
package sn.ecole.viescolaire;

import org.springframework.modulith.ApplicationModule;
