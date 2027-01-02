package sn.ecole.communication.application;

import java.util.UUID;

/** Envoi d'un SMS. Une panne lève une exception : le relais de l'outbox réessaie plus tard. */
public interface SmsGateway {

  /**
   * @param id identifiant de la notification, le même à chaque nouvelle tentative
   * @param telephone E.164
   */
  Envoi envoyer(UUID id, String telephone, String texte);

  /** Vrai si rien ne part réellement. */
  boolean simulation();

  /**
   * @param reference identifiant donné par l'opérateur
   */
  record Envoi(String reference) {}
}
