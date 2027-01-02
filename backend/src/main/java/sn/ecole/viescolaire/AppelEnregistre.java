package sn.ecole.viescolaire;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Événement de domaine : un appel vient d'être fait ou corrigé le jour même de la séance. Publié
 * dans la transaction de la saisie ; un appel fait ou corrigé un autre jour n'en publie pas.
 */
public record AppelEnregistre(UUID appelId, LocalDate date) {}
