package sn.ecole.communication.infrastructure;

import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import sn.ecole.communication.application.SmsGateway;

/**
 * Passerelle sans opérateur : rien ne part, le message se lit sur l'écran « Notifications ». La
 * passerelle réelle viendra à l'étape C. Ni le numéro ni le texte ne sont écrits dans les journaux.
 */
@Component
class SmsSimule implements SmsGateway {

  private static final Logger LOG = LoggerFactory.getLogger(SmsSimule.class);

  @Override
  public Envoi envoyer(UUID id, String telephone, String texte) {
    LOG.info("SMS simulé pour la notification {} ({} caractères)", id, texte.length());
    return new Envoi("simulation");
  }

  @Override
  public boolean simulation() {
    return true;
  }
}
