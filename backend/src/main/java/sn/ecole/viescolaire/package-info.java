/**
 * Vie scolaire : appel de chaque séance et présence des élèves (présent, absent, en retard). Les
 * billets, les justificatifs et les notifications viendront avec les PR suivantes (voir {@code
 * docs/vie-scolaire.md}).
 *
 * <p>Données de mineurs : l'enseignant ne voit que le nom et la photo des élèves de ses propres
 * séances, jamais un contact ni un motif ; aucun nom n'est écrit dans les journaux.
 *
 * <p>API publique du module : les types de ce package (aucun pour l'instant). Tout le reste est
 * interne.
 */
@ApplicationModule(displayName = "Vie scolaire")
package sn.ecole.viescolaire;

import org.springframework.modulith.ApplicationModule;
