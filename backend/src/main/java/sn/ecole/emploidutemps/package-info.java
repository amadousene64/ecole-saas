/**
 * Emploi du temps : semaine type de chaque classe en versions datées (cours avec groupe
 * facultatif), séances datées générées une fois par journée, annulations, jours non travaillés,
 * remplaçants.
 *
 * <p>L'enseignant d'une séance n'est jamais recopié : il se lit dans les affectations du module
 * {@code personnel} à la date de la séance (sauf remplaçant désigné).
 *
 * <p>API publique du module : les types de ce package (événement {@link
 * sn.ecole.emploidutemps.SeancesAnnulees}, lecture {@link
 * sn.ecole.emploidutemps.SeancesScolaires}). Tout le reste est interne.
 */
@ApplicationModule(displayName = "Emploi du temps")
package sn.ecole.emploidutemps;

import org.springframework.modulith.ApplicationModule;
