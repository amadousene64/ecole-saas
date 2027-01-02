package sn.ecole.inscription;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

/**
 * Élèves d'une classe, pour l'appel (module vie scolaire). Seulement de quoi les reconnaître : nom,
 * matricule et photo. Aucun contrôle de périmètre ici : un remplaçant voit les élèves de la séance
 * qu'il remplace sans être affecté à la classe ; le module appelant l'a vérifié.
 */
public interface ElevesDeClasse {

  /** Élèves pré-inscrits ou inscrits dans la classe, entrés au plus tard ce jour-là, par nom. */
  List<EleveInscrit> inscrits(UUID classeId, LocalDate jour);

  /** Élèves de ces inscriptions, même terminées depuis, par nom. */
  List<EleveInscrit> parInscriptions(Collection<UUID> inscriptionIds);

  /**
   * Inscriptions de l'élève pour cette année, terminées comprises.
   *
   * @throws sn.ecole.shared.domain.ErreurMetier ELEVE_INTROUVABLE si l'élève n'existe pas (ou est
   *     d'une autre école)
   */
  List<UUID> inscriptionsDe(UUID eleveId, UUID anneeId);

  /**
   * @param photoUrl URL signée valable 5 minutes, ou null sans photo
   */
  record EleveInscrit(
      UUID inscriptionId, String matricule, String prenoms, String nom, String photoUrl) {

    /** Jamais de nom ni d'URL de photo dans un journal applicatif. */
    @Override
    public String toString() {
      return "EleveInscrit[" + inscriptionId + "]";
    }
  }
}
