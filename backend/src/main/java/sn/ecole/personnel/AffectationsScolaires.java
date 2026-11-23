package sn.ecole.personnel;

import java.time.LocalDate;
import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Lecture des affectations pour les autres modules (emploi du temps, appel) : qui enseigne quoi, et
 * où, à une date. L'enseignant d'une séance n'est jamais recopié ailleurs : il se lit ici, à la
 * date de la séance, et l'historique reste juste après un remplacement d'affectation.
 */
public interface AffectationsScolaires {

  /** Enseignants de chaque classe (par matière) et maîtres titulaires, en vigueur ce jour-là. */
  Enseignants enseignantsLe(LocalDate jour);

  /**
   * Noms à afficher des utilisateurs demandés : « Prénoms NOM », ou « Compte …1234 » pour un compte
   * jamais connecté. Le module appelant a déjà vérifié que l'utilisateur peut voir ces personnes.
   */
  Map<UUID, String> noms(Collection<UUID> utilisateurs);

  record ClasseMatiere(UUID classeId, UUID matiereId) {}

  record Enseignants(Map<ClasseMatiere, UUID> parMatiere, Map<UUID, UUID> titulaires) {

    public Enseignants {
      parMatiere = Map.copyOf(parMatiere);
      titulaires = Map.copyOf(titulaires);
    }

    public Optional<UUID> deLaMatiere(UUID classeId, UUID matiereId) {
      return Optional.ofNullable(parMatiere.get(new ClasseMatiere(classeId, matiereId)));
    }

    public Optional<UUID> titulaire(UUID classeId) {
      return Optional.ofNullable(titulaires.get(classeId));
    }
  }
}
