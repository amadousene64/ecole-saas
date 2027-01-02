package sn.ecole.inscription.application;

import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.ecole.inscription.ContactsEleve;
import sn.ecole.inscription.domain.Eleve;
import sn.ecole.inscription.domain.EleveRepository;
import sn.ecole.inscription.domain.InscriptionRepository;
import sn.ecole.inscription.domain.LienParental;
import sn.ecole.inscription.domain.LienParentalRepository;
import sn.ecole.inscription.domain.Responsable;
import sn.ecole.inscription.domain.ResponsableRepository;
import sn.ecole.inscription.domain.Sexe;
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
  private final EleveRepository eleves;

  public ContactsEleveService(
      ResponsableRepository responsables,
      LienParentalRepository liens,
      InscriptionRepository inscriptions,
      EleveRepository eleves) {
    this.responsables = responsables;
    this.liens = liens;
    this.inscriptions = inscriptions;
    this.eleves = eleves;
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

  @Override
  @Transactional(readOnly = true)
  public Optional<EleveANotifier> pourNotification(UUID inscriptionId) {
    return inscriptions
        .findById(inscriptionId)
        .filter(i -> StatutInscription.ACTIFS.contains(i.getStatut()))
        .flatMap(i -> eleves.findById(i.getEleveId()))
        .map(this::aNotifier);
  }

  private EleveANotifier aNotifier(Eleve e) {
    return new EleveANotifier(
        e.getPrenoms(), e.getSexe() == Sexe.F, destinatairesNotifications(e.getId()));
  }

  @Override
  @PreAuthorize(Droits.DIRECTION)
  @Transactional(readOnly = true)
  public Correspondants correspondants(
      Collection<UUID> inscriptionIds, Collection<UUID> responsableIds) {
    Map<UUID, UUID> eleveParInscription = new HashMap<>();
    inscriptions
        .findByIdIn(inscriptionIds)
        .forEach(i -> eleveParInscription.put(i.getId(), i.getEleveId()));
    Map<UUID, Eleve> parId = new HashMap<>();
    eleves.findByIdIn(eleveParInscription.values()).forEach(e -> parId.put(e.getId(), e));
    Map<UUID, Correspondants.NomEleve> noms = new HashMap<>();
    eleveParInscription.forEach((i, eleve) -> noms.put(i, nom(parId.get(eleve))));
    noms.values().removeIf(Objects::isNull);
    Map<UUID, Correspondants.NomResponsable> parents = new HashMap<>();
    responsables.findByIdIn(responsableIds).forEach(r -> parents.put(r.getId(), nom(r)));
    return new Correspondants(noms, parents);
  }

  private static Correspondants.NomEleve nom(Eleve e) {
    return e == null
        ? null
        : new Correspondants.NomEleve(e.getMatricule(), e.getPrenoms(), e.getNom());
  }

  private static Correspondants.NomResponsable nom(Responsable r) {
    String tel = r.getTelephone();
    return new Correspondants.NomResponsable(
        r.getPrenoms(), r.getNom(), tel == null ? null : tel.substring(tel.length() - 2));
  }
}
