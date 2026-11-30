package sn.ecole.personnel.application;

/** Expressions d'autorisation du module ; rôles de l'école courante seulement. */
final class Droits {

  /** Affectations et annuaire du personnel : la direction et le censeur. */
  static final String GESTION = "hasAnyRole('DIRECTEUR','CENSEUR')";

  /** Le personnel qui enseigne ou encadre : lectures des affectations par les autres modules. */
  static final String LECTURE_EQUIPE =
      "hasAnyRole('DIRECTEUR','CENSEUR','SECRETARIAT','SURVEILLANT','ENSEIGNANT')";

  /** Ses propres cycles surveillés (périmètre des actions de surveillant). */
  static final String SURVEILLANT = "hasRole('SURVEILLANT')";

  /** Ses propres affectations en cours (« Mes classes »). */
  static final String MES_AFFECTATIONS = "hasAnyRole('ENSEIGNANT','SURVEILLANT')";

  private Droits() {}
}
