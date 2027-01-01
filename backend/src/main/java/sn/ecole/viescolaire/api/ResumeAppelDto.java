package sn.ecole.viescolaire.api;

import java.util.UUID;
import sn.ecole.viescolaire.domain.EtatAppel;

/** Où en est l'appel d'une de mes séances ; totaux à zéro tant qu'il n'est pas fait. */
public record ResumeAppelDto(UUID seanceId, EtatAppel etat, int absents, int retards) {}
