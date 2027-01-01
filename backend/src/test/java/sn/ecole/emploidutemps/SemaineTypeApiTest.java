package sn.ecole.emploidutemps;

import static org.assertj.core.api.Assertions.assertThat;
import static sn.ecole.Fixtures.CENSEUR_A;
import static sn.ecole.Fixtures.COMPTABLE_A;
import static sn.ecole.Fixtures.DIRECTEUR_A;
import static sn.ecole.Fixtures.DIRECTEUR_B;
import static sn.ecole.Fixtures.SECRETARIAT_A;
import static sn.ecole.Fixtures.SURVEILLANT_A;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

/** Semaine type : publication en versions datées, conflits, droits, périmètre, isolement. */
class SemaineTypeApiTest extends TestEmploiDuTemps {

  private String url(UUID classe) {
    return "/api/v1/classes/" + classe + "/emploi-du-temps";
  }

  @Test
  void laDirectionPublieEtLitLaSemaineTypeAvecLesEnseignants() throws Exception {
    emploiDuTempsDeLaSixiemeA();

    Reponse r = get(CENSEUR_A, A, url(sixiemeA));
    assertThat(r.statut()).isEqualTo(200);
    assertThat(r.etag()).isEqualTo("\"1\"");
    JsonNode version = r.corps().path("enVigueur");
    assertThat(version.path("valableDu").asText()).isEqualTo(JOUR.toString());
    assertThat(version.path("cours")).hasSize(4);
    JsonNode premier = version.path("cours").get(1);
    assertThat(premier.path("jour").asText()).isEqualTo("WEDNESDAY");
    assertThat(premier.path("matiere").asText()).isEqualTo("Sciences de la vie et de la Terre");
    assertThat(premier.path("debut").asText()).startsWith("10:00");
    assertThat(premier.path("enseignantId").asText()).isEqualTo(COLLEGUE.toString());
    assertThat(premier.path("enseignant").asText()).startsWith("Compte …");
    assertThat(r.corps().path("aVenir").isNull()).isTrue();
  }

  @Test
  void leSecretariatLitSansPublierLEnseignantEtLeComptableNeLisentPas() throws Exception {
    emploiDuTempsDeLaSixiemeA();
    assertThat(get(SECRETARIAT_A, A, url(sixiemeA)).statut()).isEqualTo(200);
    assertThat(publier(SECRETARIAT_A, sixiemeA, 1, DEMAIN, List.of()).code())
        .isEqualTo("ACCES_REFUSE");
    assertThat(publier(SURVEILLANT_A, sixiemeA, 1, DEMAIN, List.of()).code())
        .isEqualTo("ACCES_REFUSE");
    assertThat(get(ENSEIGNANT, A, url(sixiemeA)).code()).isEqualTo("ACCES_REFUSE");
    assertThat(get(COMPTABLE_A, A, url(sixiemeA)).code()).isEqualTo("ACCES_REFUSE");
  }

  @Test
  void leSurveillantLitLesClassesDeSesCyclesSeulementSansIndiceDExistence() throws Exception {
    emploiDuTempsDeLaSixiemeA();
    assertThat(get(SURVEILLANT_A, A, url(sixiemeA)).statut()).isEqualTo(200);
    List<String> refus = new ArrayList<>();
    for (UUID classe : List.of(ciA, UUID.randomUUID())) {
      Reponse r = get(SURVEILLANT_A, A, url(classe));
      refus.add(r.statut() + " " + r.code() + " " + r.corps().path("detail").asText());
    }
    assertThat(refus).containsOnly(refus.getFirst());
    assertThat(refus.getFirst()).startsWith("403 HORS_PERIMETRE");
  }

  @Test
  void unSurveillantQuiAUnAutreRoleNeLitQueLesClassesDeSesCycles() throws Exception {
    emploiDuTempsDeLaSixiemeA();
    // Comptable (rien ici) et surveillant du moyen : la 6e A, pas le CI A.
    surveiller(COMPTABLE_A, List.of("MOYEN"), RENTREE, null);
    assertThat(get(COMPTABLE_A, A, url(sixiemeA)).statut()).isEqualTo(200);
    assertThat(get(COMPTABLE_A, A, url(ciA)).code()).isEqualTo("HORS_PERIMETRE");
    // Enseignant de SVT en 6e A et surveillant de l'élémentaire : le CI A, pas la 6e A où il
    // enseigne (sa propre semaine passe par « Mon emploi du temps »).
    surveiller(COLLEGUE, List.of("ELEMENTAIRE"), RENTREE, null);
    assertThat(get(COLLEGUE, A, url(ciA)).statut()).isEqualTo(200);
    assertThat(get(COLLEGUE, A, url(sixiemeA)).code()).isEqualTo("HORS_PERIMETRE");
    // Une surveillance terminée (fin exclue : demain) n'ouvre plus rien le lendemain.
    UUID ancien = UUID.fromString("01930000-0000-7000-8000-0000000001e4");
    surveiller(ancien, List.of("MOYEN"), RENTREE, DEMAIN);
    assertThat(get(ancien, A, url(sixiemeA)).statut()).isEqualTo(200);
    horloge.avancer(Duration.ofDays(1));
    assertThat(get(ancien, A, url(sixiemeA)).code()).isEqualTo("HORS_PERIMETRE");
  }

  @Test
  void laSemaineTypeLueNEstJamaisMiseEnCache() throws Exception {
    emploiDuTempsDeLaSixiemeA();
    Reponse r = get(CENSEUR_A, A, url(sixiemeA));
    assertThat(r.etag()).isEqualTo("\"1\"");
    assertThat(r.brut().getHeader("Cache-Control")).contains("no-store");
  }

  @Test
  void uneAutreEcoleNeLitNiNePublieLEmploiDuTemps() throws Exception {
    emploiDuTempsDeLaSixiemeA();
    assertThat(get(DIRECTEUR_B, B, url(sixiemeA)).code()).isEqualTo("CLASSE_INTROUVABLE");
    Reponse r =
        put(
            DIRECTEUR_B,
            B,
            url(sixiemeA),
            1,
            corps("valableDu", DEMAIN.toString(), "cours", List.of()));
    assertThat(r.code()).isEqualTo("CLASSE_INTROUVABLE");
    assertThat(get(DIRECTEUR_A, A, url(sixiemeA)).corps().path("jeton").asInt()).isEqualTo(1);
  }

  @Test
  void deuxCoursDeLaClasseSurUnCreneauSontRefusesSaufDeuxGroupesDifferents() throws Exception {
    assertThat(
            publier(
                    DIRECTEUR_A,
                    sixiemeA,
                    0,
                    JOUR,
                    List.of(cours("MONDAY", m8, maths), cours("MONDAY", m8, svt)))
                .code())
        .isEqualTo("EDT_CONFLIT_CLASSE");
    // Toute la classe et un groupe : refusé aussi.
    assertThat(
            publier(
                    DIRECTEUR_A,
                    sixiemeA,
                    0,
                    JOUR,
                    List.of(
                        cours("MONDAY", m8, maths), cours("MONDAY", m8, esp, "Espagnol", salle2)))
                .code())
        .isEqualTo("EDT_CONFLIT_CLASSE");
    // Même groupe deux fois : refusé.
    assertThat(
            publier(
                    DIRECTEUR_A,
                    sixiemeA,
                    0,
                    JOUR,
                    List.of(
                        cours("MONDAY", m8, esp, "LV2", null),
                        cours("MONDAY", m8, ar, "lv2", salle2)))
                .code())
        .isEqualTo("EDT_CONFLIT_CLASSE");
    // Deux demi-groupes dans deux salles : accepté.
    publie(
        sixiemeA,
        0,
        JOUR,
        List.of(
            cours("MONDAY", m8, esp, "Espagnol", null), cours("MONDAY", m8, ar, "Arabe", salle2)));
    JsonNode version = get(DIRECTEUR_A, A, url(sixiemeA)).corps().path("enVigueur");
    assertThat(version.path("cours"))
        .extracting(c -> c.path("groupe").asText())
        .containsExactlyInAnyOrder("Espagnol", "Arabe");
  }

  @Test
  void uneSalleOuUnEnseignantDejaOccupesSontRefuses() throws Exception {
    emploiDuTempsDeLaSixiemeA();
    // La 6e B en salle 1 (celle de la 6e A) le mercredi à 10 h : salle occupée.
    assertThat(
            publier(
                    DIRECTEUR_A,
                    sixiemeB,
                    0,
                    JOUR,
                    List.of(cours("WEDNESDAY", m10, svt, null, salle1)))
                .code())
        .isEqualTo("EDT_CONFLIT_SALLE");
    // Maths en 6e B le mercredi à 8 h : son enseignant est en 6e A.
    Reponse r = publier(DIRECTEUR_A, sixiemeB, 0, JOUR, List.of(cours("WEDNESDAY", m8, maths)));
    assertThat(r.code()).isEqualTo("EDT_CONFLIT_ENSEIGNANT");
    assertThat(r.corps().path("detail").asText()).contains("6E A");
    // Dans sa propre salle, un autre jour : accepté.
    publie(sixiemeB, 0, JOUR, List.of(cours("FRIDAY", m8, maths)));
  }

  @Test
  void unCreneauDUnAutreCycleOuUneMatiereHorsCycleSontRefuses() throws Exception {
    assertThat(publier(DIRECTEUR_A, sixiemeA, 0, JOUR, List.of(cours("MONDAY", e8, maths))).code())
        .isEqualTo("CRENEAU_INVALIDE");
    assertThat(
            publier(DIRECTEUR_A, sixiemeA, 0, JOUR, List.of(cours("WEDNESDAY", m15, maths))).code())
        .as("le créneau de 15 h n'a pas lieu le mercredi")
        .isEqualTo("CRENEAU_INVALIDE");
    assertThat(
            publier(DIRECTEUR_A, sixiemeA, 0, JOUR, List.of(cours("MONDAY", m8, matiere("PHILO"))))
                .code())
        .isEqualTo("MATIERE_HORS_CYCLE");
    assertThat(publier(DIRECTEUR_A, ciA, 0, JOUR, List.of(cours("MONDAY", e8, maths))).code())
        .isEqualTo("EDT_DEMI_JOURNEE");
  }

  @Test
  void uneNouvelleVersionPrendEffetAuPlusTotDemainEtExigeLeJetonLu() throws Exception {
    emploiDuTempsDeLaSixiemeA();
    assertThat(publier(DIRECTEUR_A, sixiemeA, 1, JOUR, List.of()).code())
        .isEqualTo("EDT_DATE_EFFET");
    assertThat(publier(DIRECTEUR_A, sixiemeA, 0, DEMAIN, List.of()).code())
        .isEqualTo("CONFLIT_VERSION");
    publie(sixiemeA, 1, DEMAIN, List.of(cours("THURSDAY", m8, maths)));

    JsonNode aujourdhui = get(DIRECTEUR_A, A, url(sixiemeA)).corps();
    assertThat(aujourdhui.path("jeton").asInt()).isEqualTo(2);
    assertThat(aujourdhui.path("enVigueur").path("valableAu").asText())
        .isEqualTo(DEMAIN.toString());
    assertThat(aujourdhui.path("aVenir").path("cours")).hasSize(1);
    JsonNode demain = get(DIRECTEUR_A, A, url(sixiemeA) + "?date=" + DEMAIN).corps();
    assertThat(demain.path("enVigueur").path("cours")).hasSize(1);

    // Une version future pas encore entrée en vigueur est remplacée, et retirée.
    publie(sixiemeA, 2, DEMAIN, List.of());
    assertThat(
            superUtilisateur()
                .queryForObject(
                    "SELECT count(*) FROM ecole.semaine_type WHERE classe_id = ?"
                        + " AND supprime_le IS NOT NULL",
                    Integer.class,
                    sixiemeA))
        .isEqualTo(1);
  }

  @Test
  void laPublicationEstJournaliseeSansNom() throws Exception {
    emploiDuTempsDeLaSixiemeA();
    String details =
        superUtilisateur()
            .queryForObject(
                "SELECT details::text FROM ecole.journal_audit WHERE action = 'SEMAINE_TYPE_PUBLIEE'"
                    + " AND details->>'classe' = ?",
                String.class,
                sixiemeA.toString());
    assertThat(details).contains(sixiemeA.toString()).contains("\"cours\": 4");
  }

  @Test
  void laSemaineDeLEnseignantDitSesCoursEtLesDemiJourneesDuTitulaire() throws Exception {
    emploiDuTempsDeLaSixiemeA();
    Reponse moi = get(ENSEIGNANT, A, "/api/v1/moi/emploi-du-temps");
    assertThat(moi.statut()).isEqualTo(200);
    assertThat(moi.corps()).hasSize(3);
    assertThat(moi.corps())
        .allSatisfy(c -> assertThat(c.path("matiere").asText()).isEqualTo("Mathématiques"));

    JsonNode maitre = get(MAITRE, A, "/api/v1/moi/emploi-du-temps").corps();
    // Lundi, mardi, jeudi, vendredi : matin et après-midi ; mercredi : le matin seulement.
    assertThat(maitre).hasSize(9);
    assertThat(maitre.get(0).path("demiJournee").asText()).isEqualTo("MATIN");
    assertThat(maitre.get(0).path("debut").asText()).startsWith("08:00");
    assertThat(maitre.get(0).path("fin").asText()).startsWith("12:30");

    assertThat(get(DIRECTEUR_A, A, "/api/v1/moi/emploi-du-temps").code()).isEqualTo("ACCES_REFUSE");
  }
}
