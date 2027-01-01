package sn.ecole.viescolaire.api;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;
import sn.ecole.etablissement.CodeCycle;
import sn.ecole.viescolaire.domain.EtatAppel;
import sn.ecole.viescolaire.domain.StatutPresence;

/**
 * Feuille d'appel d'une séance. {@code version} et {@code faitLe} : absents tant que l'appel n'est
 * pas fait. {@code modifiable} : l'enseignant peut l'enregistrer ou le corriger maintenant.
 */
public record AppelDto(
    UUID seanceId,
    Integer version,
    LocalDate date,
    LocalTime debut,
    LocalTime fin,
    String classe,
    CodeCycle codeCycle,
    String matiere,
    String salle,
    String groupe,
    EtatAppel etat,
    boolean modifiable,
    Instant faitLe,
    List<EleveAppel> eleves) {

  /** {@code photoUrl} : URL signée valable 5 minutes ; {@code heureArrivee} : pour un retard. */
  public record EleveAppel(
      UUID inscriptionId,
      String matricule,
      String prenoms,
      String nom,
      String photoUrl,
      StatutPresence statut,
      LocalTime heureArrivee) {

    /** Jamais de nom ni d'URL de photo dans un journal applicatif. */
    @Override
    public String toString() {
      return "EleveAppel[" + inscriptionId + "]";
    }
  }
}
