package sn.ecole.communication.application;

import java.util.Map;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import sn.ecole.shared.application.OutboxPublisher;
import sn.ecole.viescolaire.AppelEnregistre;

/** Appel fait ou corrigé : prépare les messages plus tard, dans la même transaction (outbox). */
@Component
class EcouteAppels {

  static final String ABSENCES_A_ANNONCER = "AbsencesAAnnoncer";
  static final String CORRECTIONS_A_ANNONCER = "CorrectionsAAnnoncer";

  private final OutboxPublisher outbox;
  private final ReglesEnvoi regles;

  EcouteAppels(OutboxPublisher outbox, ReglesEnvoi regles) {
    this.outbox = outbox;
    this.regles = regles;
  }

  @EventListener
  @Transactional(propagation = Propagation.MANDATORY)
  void appelEnregistre(AppelEnregistre e) {
    outbox.publier("Appel", e.appelId(), ABSENCES_A_ANNONCER, Map.of(), regles.delai());
    outbox.publier(
        "Appel", e.appelId(), CORRECTIONS_A_ANNONCER, Map.of(), regles.delaiCorrection());
  }
}
