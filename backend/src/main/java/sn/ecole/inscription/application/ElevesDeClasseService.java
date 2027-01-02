package sn.ecole.inscription.application;

import java.time.LocalDate;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.ecole.inscription.ElevesDeClasse;
import sn.ecole.inscription.domain.Eleve;
import sn.ecole.inscription.domain.EleveRepository;
import sn.ecole.inscription.domain.Inscription;
import sn.ecole.inscription.domain.InscriptionRepository;
import sn.ecole.inscription.domain.StatutInscription;
import sn.ecole.shared.domain.StockageFichiers;

/** Implémentation de {@link ElevesDeClasse}, même liste que « Mes classes ». */
@Service
@Transactional(readOnly = true)
public class ElevesDeClasseService implements ElevesDeClasse {

  private final InscriptionRepository inscriptions;
  private final EleveRepository eleves;
  private final StockageFichiers stockage;

  public ElevesDeClasseService(
      InscriptionRepository inscriptions, EleveRepository eleves, StockageFichiers stockage) {
    this.inscriptions = inscriptions;
    this.eleves = eleves;
    this.stockage = stockage;
  }

  @Override
  @PreAuthorize(Droits.APPEL)
  public List<EleveInscrit> inscrits(UUID classeId, LocalDate jour) {
    return versPublic(
        inscriptions.findByClasseIdAndStatutIn(classeId, StatutInscription.ACTIFS).stream()
            .filter(i -> !i.getDateEntree().isAfter(jour))
            .toList());
  }

  @Override
  @PreAuthorize(Droits.APPEL)
  public List<EleveInscrit> parInscriptions(Collection<UUID> inscriptionIds) {
    return inscriptionIds.isEmpty()
        ? List.of()
        : versPublic(inscriptions.findByIdIn(inscriptionIds));
  }

  @Override
  @PreAuthorize(Droits.ASSIDUITE)
  public List<UUID> inscriptionsDe(UUID eleveId, UUID anneeId) {
    eleves.findById(eleveId).orElseThrow(Erreurs::eleveIntrouvable);
    return inscriptions.findByEleveIdOrderByDateEntreeDesc(eleveId).stream()
        .filter(i -> i.getAnneeId().equals(anneeId))
        .map(Inscription::getId)
        .toList();
  }

  private List<EleveInscrit> versPublic(List<Inscription> liste) {
    if (liste.isEmpty()) {
      return List.of();
    }
    Map<UUID, Eleve> parId = new HashMap<>();
    eleves
        .findByIdIn(liste.stream().map(Inscription::getEleveId).distinct().toList())
        .forEach(e -> parId.put(e.getId(), e));
    return liste.stream()
        .filter(i -> parId.containsKey(i.getEleveId()))
        .sorted(Comparator.comparing(i -> parId.get(i.getEleveId()).getNomRecherche()))
        .map(i -> versPublic(i.getId(), parId.get(i.getEleveId())))
        .toList();
  }

  private EleveInscrit versPublic(UUID inscriptionId, Eleve e) {
    String photo =
        e.getPhotoCle() == null
            ? null
            : stockage.urlSignee(e.getPhotoCle(), EleveService.VALIDITE_URL).toString();
    return new EleveInscrit(inscriptionId, e.getMatricule(), e.getPrenoms(), e.getNom(), photo);
  }
}
