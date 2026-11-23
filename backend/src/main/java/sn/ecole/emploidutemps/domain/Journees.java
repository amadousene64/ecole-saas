package sn.ecole.emploidutemps.domain;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Génération des séances, sûre en concurrence : la journée se marque une seule fois par école, et
 * une séance s'insère au plus une fois (unicité classe, date, début, groupe).
 */
public interface Journees {

  /**
   * Marque la journée comme générée. Vrai si cet appel l'a marquée (il doit générer ses séances) ;
   * faux si elle l'était déjà, éventuellement par une transaction concurrente, attendue jusqu'à sa
   * validation.
   */
  boolean marquer(LocalDate date);

  /** Journées déjà générées à partir de {@code date} (incluse), par date. */
  List<LocalDate> genereesDepuis(LocalDate date);

  /** Insère la séance, sauf si sa place (classe, date, début, groupe) est déjà prise. */
  void inserer(Seance seance, UUID auteur);

  /** Verrou de transaction sur l'emploi du temps d'une classe (publication d'une version). */
  void verrouillerClasse(UUID classeId);
}
