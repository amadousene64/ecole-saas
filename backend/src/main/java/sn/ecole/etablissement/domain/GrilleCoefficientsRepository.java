package sn.ecole.etablissement.domain;

import java.util.List;

/** Port de persistance : toujours limité à l'école courante (filtre Hibernate + RLS). */
public interface GrilleCoefficientsRepository {

  List<GrilleCoefficients> findAll();

  /** Enregistre et écrit tout de suite (l'index unique joue avant la suite). */
  GrilleCoefficients saveAndFlush(GrilleCoefficients grille);
}
