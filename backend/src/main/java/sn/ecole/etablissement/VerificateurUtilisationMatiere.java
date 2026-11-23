package sn.ecole.etablissement;

import java.util.UUID;

/**
 * Port implémenté par les modules qui citent une matière (affectations, emploi du temps, plus tard
 * notes) : une matière utilisée ne se supprime plus, elle se désactive. Appelé dans la transaction
 * de suppression.
 */
public interface VerificateurUtilisationMatiere {

  /** Vrai si au moins une donnée, quelle que soit l'année, cite la matière. */
  boolean matiereUtilisee(UUID matiereId);
}
