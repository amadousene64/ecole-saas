package sn.ecole.inscription;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Pour les autres modules (vie scolaire, communication, finance) : qui peut consulter un élève, qui
 * prévenir. Un responsable dont l'accès à l'espace parent est retiré n'apparaît jamais, ni comme
 * parent autorisé ni comme destinataire.
 */
public interface ContactsEleve {

  /** Vrai si l'utilisateur est un parent lié à l'élève avec accès à l'espace parent. */
  boolean estParentAutorise(UUID utilisateurId, UUID eleveId);

  /** Responsables à notifier pour cet élève (accès à l'espace parent et notifications actifs). */
  List<Destinataire> destinatairesNotifications(UUID eleveId);

  /**
   * L'élève de cette inscription et ses responsables à notifier. Vide si l'élève a quitté l'école.
   * Pour une tâche de fond, sans utilisateur connecté.
   */
  Optional<EleveANotifier> pourNotification(UUID inscriptionId);

  /**
   * @param feminin accord du message
   */
  record EleveANotifier(String prenoms, boolean feminin, List<Destinataire> destinataires) {

    @Override
    public String toString() {
      return "EleveANotifier[***]";
    }
  }

  /**
   * Élèves de ces inscriptions et leurs responsables, pour afficher les messages envoyés. Réservé
   * au directeur.
   */
  Correspondants correspondants(Collection<UUID> inscriptionIds, Collection<UUID> responsableIds);

  /** Par identifiant d'inscription et de responsable , pour afficher. */
  record Correspondants(Map<UUID, NomEleve> eleves, Map<UUID, NomResponsable> responsables) {

    public record NomEleve(String matricule, String prenoms, String nom) {

      @Override
      public String toString() {
        return "NomEleve[***]";
      }
    }

    public record NomResponsable(String prenoms, String nom) {

      @Override
      public String toString() {
        return "NomResponsable[***]";
      }
    }

    @Override
    public String toString() {
      return "Correspondants[***]";
    }
  }

  /**
   * Responsables à joindre pour un élève absent ou en retard, à appeler d'abord en tête ; personne
   * si l'élève a quitté l'école. Le module vie scolaire a vérifié que l'élève est bien signalé,
   * dans une classe que l'utilisateur suit.
   */
  List<Contact> aJoindre(UUID inscriptionId);

  /**
   * @param lien PERE, MERE, TUTEUR ou AUTRE
   * @param telephone E.164
   */
  record Contact(String lien, String prenoms, String nom, String telephone, boolean urgence) {

    @Override
    public String toString() {
      return "Contact[***]";
    }
  }

  /**
   * @param utilisateurId compte relié au responsable, ou null s'il n'a pas encore activé son compte
   * @param telephone E.164, pour le SMS de secours
   */
  record Destinataire(UUID responsableId, UUID utilisateurId, String telephone) {

    @Override
    public String toString() {
      return "Destinataire[" + responsableId + "]";
    }
  }
}
