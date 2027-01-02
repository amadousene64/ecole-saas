package sn.ecole.viescolaire.api;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;
import sn.ecole.etablissement.CodeCycle;
import sn.ecole.viescolaire.domain.EtatAppel;
import sn.ecole.viescolaire.domain.StatutPresence;

/** Appels d'une journée, et élèves absents ou en retard à au moins une séance. */
public record SuiviAppelsDto(LocalDate date, List<LigneAppel> appels, List<EleveSignale> eleves) {

  public record LigneAppel(
      UUID seanceId,
      LocalTime debut,
      LocalTime fin,
      String classe,
      CodeCycle codeCycle,
      String matiere,
      String groupe,
      String enseignant,
      EtatAppel etat,
      int absents,
      int retards) {}

  public record EleveSignale(
      UUID inscriptionId,
      String matricule,
      String prenoms,
      String nom,
      String classe,
      CodeCycle codeCycle,
      List<SeanceSignalee> seances) {

    /** Jamais de nom dans un journal applicatif. */
    @Override
    public String toString() {
      return "EleveSignale[" + inscriptionId + "]";
    }
  }

  public record SeanceSignalee(
      UUID seanceId,
      LocalTime debut,
      LocalTime fin,
      String matiere,
      StatutPresence statut,
      LocalTime heureArrivee) {}
}
