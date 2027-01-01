package sn.ecole.inscription.domain;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Port de persistance : toujours limité à l'école courante (filtre Hibernate + RLS). */
public interface InscriptionRepository {

  Optional<Inscription> findById(UUID id);

  List<Inscription> findByIdIn(Collection<UUID> ids);

  List<Inscription> findByEleveIdOrderByDateEntreeDesc(UUID eleveId);

  List<Inscription> findByEleveIdInAndStatutIn(
      Collection<UUID> eleveIds, Collection<StatutInscription> statuts);

  Optional<Inscription> findFirstByEleveIdAndAnneeIdAndStatutIn(
      UUID eleveId, UUID anneeId, Collection<StatutInscription> statuts);

  List<Inscription> findByClasseIdAndStatutIn(UUID classeId, Collection<StatutInscription> statuts);

  long countByClasseIdAndStatutIn(UUID classeId, Collection<StatutInscription> statuts);

  /** Inscriptions de ces statuts par classe de l'année ; une classe sans inscrit est absente. */
  List<EffectifClasse> compterParClasse(UUID anneeId, Collection<StatutInscription> statuts);

  boolean existsByClasseId(UUID classeId);

  boolean existsByEleveId(UUID eleveId);

  Inscription save(Inscription inscription);

  /** Enregistre et écrit tout de suite (la contrainte d'unicité joue avant la suite). */
  Inscription saveAndFlush(Inscription inscription);

  /** Projection du comptage par classe. */
  interface EffectifClasse {
    UUID getClasseId();

    long getNombre();
  }
}
