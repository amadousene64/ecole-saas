package sn.ecole.etablissement;

import java.util.UUID;

/**
 * Port implémenté par les modules qui placent des données sur un créneau (emploi du temps) : un
 * créneau utilisé ne se supprime plus et ne change plus d'horaire, de jours ni de type ; il se
 * désactive, et un nouvel horaire passe par un nouveau créneau. Appelé dans la transaction de
 * modification.
 */
public interface VerificateurUtilisationCreneau {

  /** Vrai si au moins une donnée, quelle que soit l'année, cite le créneau. */
  boolean creneauUtilise(UUID creneauId);
}
