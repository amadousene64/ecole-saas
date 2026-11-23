package sn.ecole.emploidutemps;

import static org.assertj.core.api.Assertions.assertThat;
import static sn.ecole.Fixtures.DIRECTEUR_A;
import static sn.ecole.Fixtures.SECRETARIAT_A;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

/**
 * Matière, créneau ou classe utilisés par l'emploi du temps (ou par une affectation) : suppression
 * refusée, désactivation proposée ; changer l'horaire d'un créneau utilisé est refusé.
 */
class UtilisationApiTest extends TestEmploiDuTemps {

  private JsonNode creneauLu(UUID cycle, UUID id) throws Exception {
    for (JsonNode c : get(DIRECTEUR_A, A, "/api/v1/cycles/" + cycle + "/creneaux").corps()) {
      if (id.toString().equals(c.path("id").asText())) {
        return c;
      }
    }
    throw new AssertionError("Créneau introuvable");
  }

  @Test
  void uneMatiereUtiliseeNeSeSupprimePasElleSeDesactive() throws Exception {
    emploiDuTempsDeLaSixiemeA();
    UUID esp = matiere("ESP");
    // Citée par une affectation seulement (maths) ou par l'emploi du temps : refusée.
    assertThat(delete(SECRETARIAT_A, A, "/api/v1/matieres/" + maths).code())
        .isEqualTo("MATIERE_UTILISEE");
    // Non utilisée : supprimée.
    assertThat(delete(SECRETARIAT_A, A, "/api/v1/matieres/" + esp).statut()).isEqualTo(204);
    // Désactivée, elle reste dans la semaine type publiée.
    JsonNode svtLue = null;
    for (JsonNode m : get(DIRECTEUR_A, A, "/api/v1/matieres").corps()) {
      if (svt.toString().equals(m.path("id").asText())) {
        svtLue = m;
      }
    }
    Reponse desactivee =
        put(
            DIRECTEUR_A,
            A,
            "/api/v1/matieres/" + svt,
            svtLue.path("version").asInt(),
            corps(
                "code",
                "SVT",
                "libelle",
                svtLue.path("libelle").asText(),
                "cycles",
                Set.of("MOYEN", "SECONDAIRE"),
                "ordre",
                90,
                "actif",
                false));
    assertThat(desactivee.statut()).as(desactivee.corps().toString()).isEqualTo(200);
    assertThat(
            get(DIRECTEUR_A, A, "/api/v1/classes/" + sixiemeA + "/emploi-du-temps")
                .corps()
                .path("enVigueur")
                .path("cours"))
        .hasSize(4);
    // Mais elle n'est plus proposée dans une nouvelle version.
    assertThat(publier(DIRECTEUR_A, sixiemeA, 1, DEMAIN, List.of(cours("MONDAY", m8, svt))).code())
        .isEqualTo("MATIERE_HORS_CYCLE");
  }

  @Test
  void unCreneauUtiliseNeSeSupprimeNiNeChangeDHoraireIlSeDesactive() throws Exception {
    emploiDuTempsDeLaSixiemeA();
    UUID libre = creneau(moyen, "17:00", "18:00", List.of("MONDAY"));
    assertThat(delete(DIRECTEUR_A, A, "/api/v1/creneaux/" + m8).code())
        .isEqualTo("CRENEAU_UTILISE");
    assertThat(delete(DIRECTEUR_A, A, "/api/v1/creneaux/" + libre).statut()).isEqualTo(204);

    JsonNode lu = creneauLu(moyen, m8);
    int version = lu.path("version").asInt();
    List<String> semaine = List.of("MONDAY", "TUESDAY", "WEDNESDAY", "THURSDAY", "FRIDAY");
    assertThat(
            put(
                    DIRECTEUR_A,
                    A,
                    "/api/v1/creneaux/" + m8,
                    version,
                    corps("debut", "08:15", "fin", "10:00", "jours", semaine))
                .code())
        .isEqualTo("CRENEAU_UTILISE");
    // Libellé et désactivation : acceptés.
    Reponse r =
        put(
            DIRECTEUR_A,
            A,
            "/api/v1/creneaux/" + m8,
            version,
            corps(
                "debut", "08:00", "fin", "10:00", "jours", semaine, "libelle", "M1", "actif",
                false));
    assertThat(r.statut()).as(r.corps().toString()).isEqualTo(200);
    assertThat(r.corps().path("actif").asBoolean()).isFalse();
    // Désactivé : toujours dans les séances, plus proposé dans une nouvelle version.
    assertThat(seancesDe(DIRECTEUR_A, DEMAIN, sixiemeA)).hasSize(2);
    assertThat(
            publier(DIRECTEUR_A, sixiemeA, 1, DEMAIN, List.of(cours("MONDAY", m8, maths))).code())
        .isEqualTo("CRENEAU_INVALIDE");
  }

  @Test
  void uneClasseAvecUnEmploiDuTempsNeSeSupprimePlus() throws Exception {
    publie(sixiemeB, 0, JOUR, List.of(cours("FRIDAY", m8, matiere("FR"))));
    assertThat(delete(DIRECTEUR_A, A, "/api/v1/classes/" + sixiemeB).code())
        .isEqualTo("CLASSE_UTILISEE");
  }
}
