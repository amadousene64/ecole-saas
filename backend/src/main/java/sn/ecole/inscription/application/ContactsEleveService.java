package sn.ecole.inscription.application;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.ecole.inscription.ContactsEleve;
import sn.ecole.inscription.domain.InscriptionRepository;
import sn.ecole.inscription.domain.LienParental;
import sn.ecole.inscription.domain.LienParentalRepository;
import sn.ecole.inscription.domain.Responsable;
import sn.ecole.inscription.domain.ResponsableRepository;
import sn.ecole.inscription.domain.StatutInscription;

/**
 * Implémentation de {@link ContactsEleve}. Appelée par d'autres modules dans l'école courante, à
 * partir d'un cas d'usage qui a déjà contrôlé ses propres droits (ou d'un traitement de fond) : pas
 * de {@code @PreAuthorize} ici, sauf pour les téléphones lus à la demande d'une personne.
 */
@Service
@Transactional(readOnly = true)
public class ContactsEleveService implements ContactsEleve {

  private final ResponsableRepository responsables;
  private final LienParentalRepository liens;
  private final InscriptionRepository inscriptions;

  public ContactsEleveService(
      ResponsableRepository responsables,
      LienParentalRepository liens,
      InscriptionRepository inscriptions) {
    this.responsables = responsables;
    this.liens = liens;
    this.inscriptions = inscriptions;
  }

  @Override
  @PreAuthorize(Droits.CONTACTS_ABSENT)
  public List<Contact> aJoindre(UUID inscriptionId) {
    List<LienParental> joignables =
        inscriptions
            .findById(inscriptionId)
            .filter(i -> StatutInscription.ACTIFS.contains(i.getStatut()))
            .map(i -> liens.findByEleveId(i.getEleveId()))
            .orElse(List.of())
            .stream()
            .filter(LienParental::isAccesEspaceParent)
            .sorted(
                Comparator.comparing(LienParental::isContactUrgence)
                    .thenComparing(LienParental::isResponsableLegal)
                    .reversed())
            .toList();
    Map<UUID, Responsable> parId = new HashMap<>();
    responsables
        .findByIdIn(joignables.stream().map(LienParental::getResponsableId).toList())
        .forEach(r -> parId.put(r.getId(), r));
    return joignables.stream()
        .filter(l -> parId.containsKey(l.getResponsableId()))
        .map(l -> contact(l, parId.get(l.getResponsableId())))
        .toList();
  }

  private static Contact contact(LienParental lien, Responsable r) {
    return new Contact(
        lien.getType().name(),
        r.getPrenoms(),
        r.getNom(),
        r.getTelephone(),
        lien.isContactUrgence());
  }

  @Override
  public boolean estParentAutorise(UUID utilisateurId, UUID eleveId) {
    return responsables
        .findByUtilisateurId(utilisateurId)
        .flatMap(r -> liens.findByEleveIdAndResponsableId(eleveId, r.getId()))
        .map(LienParental::isAccesEspaceParent)
        .orElse(false);
  }

  @Override
  public List<Destinataire> destinatairesNotifications(UUID eleveId) {
    List<LienParental> notifies =
        liens.findByEleveId(eleveId).stream().filter(LienParental::notifie).toList();
    return responsables
        .findByIdIn(notifies.stream().map(LienParental::getResponsableId).toList())
        .stream()
        .map(r -> new Destinataire(r.getId(), r.getUtilisateurId(), r.getTelephone()))
        .toList();
  }
}
