package sn.ecole.etablissement;

import java.util.Optional;

/**
 * Nom et téléphone de l'école courante, pour signer un message envoyé aux familles. Informations
 * publiques : lisibles par une tâche de fond, sans utilisateur connecté.
 */
public interface CoordonneesEcole {

  /** Vide tant que le profil de l'école n'est pas créé. */
  Optional<Coordonnees> coordonnees();

  /**
   * @param telephone E.164, ou null
   */
  record Coordonnees(String nom, String telephone) {}
}
