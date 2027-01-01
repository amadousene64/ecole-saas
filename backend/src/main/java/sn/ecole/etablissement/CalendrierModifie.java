package sn.ecole.etablissement;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Événement de domaine : un jour férié ou des vacances ont été ajoutés, modifiés ou retirés entre
 * {@code debut} et {@code fin} (inclus) pour l'année. Publié dans la transaction de la modification
 * : l'emploi du temps retire ou génère les séances des journées concernées.
 */
public record CalendrierModifie(UUID anneeId, LocalDate debut, LocalDate fin) {}
