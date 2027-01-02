package sn.ecole.communication.application;

import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.ecole.communication.domain.NiveauPlafond;
import sn.ecole.communication.domain.ReglageNotifications;
import sn.ecole.communication.domain.ReglageNotificationsRepository;
import sn.ecole.shared.application.JournalAudit;
import sn.ecole.shared.domain.ContexteTenant;
import sn.ecole.shared.domain.ErreurMetier;
import sn.ecole.shared.domain.TypeErreur;

/** Activation et plafond des SMS de l'école, par le directeur. Désactivés au départ. */
@Service
@Transactional
public class ReglageNotificationsService {

  /** Version rendue tant que l'école n'a rien réglé. */
  static final int SANS_REGLAGE = -1;

  /**
   * @param consommes SMS partis depuis le début du mois
   * @param prixUnitaire estimation en FCFA, pour donner un ordre de grandeur
   */
  public record VueReglage(
      int version,
      boolean actif,
      int plafondMensuel,
      long consommes,
      NiveauPlafond niveau,
      boolean simulation,
      long prixUnitaire) {}

  private final ReglageNotificationsRepository reglages;
  private final PlafondSms plafond;
  private final SmsGateway passerelle;
  private final JournalAudit journal;
  private final long prixUnitaire;

  ReglageNotificationsService(
      ReglageNotificationsRepository reglages,
      PlafondSms plafond,
      SmsGateway passerelle,
      JournalAudit journal,
      @Value("${ecole.notifications.prix-sms:12}") long prixUnitaire) {
    this.reglages = reglages;
    this.plafond = plafond;
    this.passerelle = passerelle;
    this.journal = journal;
    this.prixUnitaire = prixUnitaire;
  }

  @PreAuthorize(Droits.DIRECTION)
  @Transactional(readOnly = true)
  public VueReglage lire() {
    return vue(reglages.findFirstBy().orElseGet(ReglageNotifications::new));
  }

  @PreAuthorize(Droits.DIRECTION)
  public VueReglage regler(int version, boolean actif, int plafondMensuel) {
    ReglageNotifications r = reglages.verrouiller().orElseGet(ReglageNotifications::new);
    if (version(r) != version) {
      throw conflit();
    }
    Map<String, Object> avant = details(r);
    r.regler(actif, plafondMensuel);
    ReglageNotifications enregistre = enregistrer(r);
    journal.consigner(
        "NOTIFICATIONS_REGLEES",
        "Tenant",
        ContexteTenant.exiger(),
        Map.of("avant", avant, "apres", details(enregistre)));
    return vue(enregistre);
  }

  /** Deux premiers réglages simultanés : l'index unique refuse le second. */
  private ReglageNotifications enregistrer(ReglageNotifications r) {
    try {
      return reglages.saveAndFlush(r);
    } catch (DataIntegrityViolationException e) {
      throw conflit();
    }
  }

  private static ErreurMetier conflit() {
    return new ErreurMetier(
        "CONFLIT_VERSION",
        TypeErreur.CONFLIT,
        "La donnée a été modifiée entre-temps : rechargez-la puis recommencez.");
  }

  private static int version(ReglageNotifications r) {
    return r.getVersion() == null ? SANS_REGLAGE : r.getVersion();
  }

  private static Map<String, Object> details(ReglageNotifications r) {
    return Map.of("actif", r.isActif(), "plafond", r.getPlafondMensuel());
  }

  private VueReglage vue(ReglageNotifications r) {
    long consommes = plafond.consommes();
    return new VueReglage(
        version(r),
        r.isActif(),
        r.getPlafondMensuel(),
        consommes,
        r.niveau(consommes),
        passerelle.simulation(),
        prixUnitaire);
  }
}
