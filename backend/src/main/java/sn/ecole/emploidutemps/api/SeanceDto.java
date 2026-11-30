package sn.ecole.emploidutemps.api;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;
import sn.ecole.emploidutemps.domain.CauseAnnulation;
import sn.ecole.emploidutemps.domain.DemiJournee;
import sn.ecole.emploidutemps.domain.StatutSeance;
import sn.ecole.etablissement.CodeCycle;

/**
 * Séance d'une journée. {@code enseignantId} : celui qui fait l'appel (le remplaçant s'il y en a
 * un) ; {@code remplacantId} : nul sans remplacement. {@code cause}, {@code motif} et {@code
 * enseignantPrevuId} : absents pour l'enseignant (le remplaçant compris), qui voit seulement le
 * statut.
 */
public record SeanceDto(
    UUID id,
    Integer version,
    LocalDate date,
    LocalTime debut,
    LocalTime fin,
    UUID classeId,
    String classe,
    CodeCycle codeCycle,
    UUID creneauId,
    UUID matiereId,
    String matiere,
    String salle,
    String groupe,
    DemiJournee demiJournee,
    StatutSeance statut,
    CauseAnnulation cause,
    String motif,
    UUID enseignantPrevuId,
    UUID enseignantId,
    String enseignant,
    UUID remplacantId) {}
