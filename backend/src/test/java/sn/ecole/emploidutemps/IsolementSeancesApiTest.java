package sn.ecole.emploidutemps;

import static org.assertj.core.api.Assertions.assertThat;
import static sn.ecole.Fixtures.DIRECTEUR_A;
import static sn.ecole.Fixtures.DIRECTEUR_B;
import static sn.ecole.Fixtures.SURVEILLANT_B;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import sn.ecole.Fixtures;
import tools.jackson.databind.JsonNode;

/**
 * L'école B ne voit ni ne modifie rien de l'école A, point d'accès par point d'accès : séances du
 * surveillant et de l'enseignant, semaine de l'enseignant, rétablissement, remplaçant, annulation
 * en masse, jours non travaillés, réglage de l'appel.
 */
class IsolementSeancesApiTest extends TestEmploiDuTemps {

  /** Enseignant de l'école B seulement. */
  private static final UUID ENSEIGNANT_B = UUID.fromString("01930000-0000-7000-8000-0000000002e1");

  private UUID anneeB;

  @BeforeEach
  void ecoleB() throws Exception {
    emploiDuTempsDeLaSixiemeA();
    anneeB = creerEtOuvrirAnnee(DIRECTEUR_B, B);
    cycle(DIRECTEUR_B, B, "MOYEN");
    Fixtures.appartenance(superUtilisateur(), B, ENSEIGNANT_B, "ENSEIGNANT");
    Reponse r =
        post(
            DIRECTEUR_B,
            B,
            "/api/v1/affectations",
            corps(
                "type",
                "SURVEILLANCE",
                "anneeId",
                anneeB,
                "utilisateurId",
                SURVEILLANT_B,
                "cycles",
                List.of("MOYEN"),
                "debut",
                RENTREE.toString()));
    assertThat(r.statut()).as(r.corps().toString()).isEqualTo(201);
  }

  @Test
  void leSurveillantDeBNeVoitNiNAnnuleLesSeancesDeA() throws Exception {
    assertThat(get(SURVEILLANT_B, B, "/api/v1/surveillance/seances").corps()).isEmpty();
    JsonNode s = seance(JOUR, sixiemeA, "10:00");
    Reponse r =
        envoyerB(
            HttpMethod.POST,
            SURVEILLANT_B,
            "/api/v1/seances/" + s.path("id").asText() + "/absence-enseignant",
            s,
            null);
    assertThat(r.code()).isEqualTo("HORS_PERIMETRE");
    assertThat(seance(JOUR, sixiemeA, "10:00").path("statut").asText()).isEqualTo("PREVUE");
  }

  @Test
  void lEnseignantDeANeVoitRienDeADansLEcoleB() throws Exception {
    // Le même compte, enseignant dans les deux écoles : dans B, ni ses séances ni sa semaine de A.
    Fixtures.appartenance(superUtilisateur(), B, ENSEIGNANT, "ENSEIGNANT");
    assertThat(get(ENSEIGNANT, A, "/api/v1/moi/seances").corps()).hasSize(1);
    assertThat(get(ENSEIGNANT, B, "/api/v1/moi/seances").corps()).isEmpty();
    assertThat(get(ENSEIGNANT, A, "/api/v1/moi/emploi-du-temps").corps()).isNotEmpty();
    assertThat(get(ENSEIGNANT, B, "/api/v1/moi/emploi-du-temps").corps()).isEmpty();
  }

  @Test
  void laDirectionDeBNeRetablitNiNeRemplaceDansA() throws Exception {
    JsonNode s = seance(DEMAIN, sixiemeA, "08:00");
    String id = s.path("id").asText();
    JsonNode annulee = annuler(DIRECTEUR_A, s, corps("motif", "Conseil de classe")).corps();

    assertThat(
            envoyerB(
                    HttpMethod.DELETE,
                    DIRECTEUR_B,
                    "/api/v1/seances/" + id + "/annulation",
                    annulee,
                    null)
                .code())
        .isEqualTo("SEANCE_INTROUVABLE");
    assertThat(
            envoyerB(
                    HttpMethod.PUT,
                    DIRECTEUR_B,
                    "/api/v1/seances/" + id + "/remplacant",
                    annulee,
                    corps("remplacantId", ENSEIGNANT_B))
                .code())
        .isEqualTo("SEANCE_INTROUVABLE");
    assertThat(
            envoyerB(
                    HttpMethod.DELETE,
                    DIRECTEUR_B,
                    "/api/v1/seances/" + id + "/remplacant",
                    annulee,
                    null)
                .code())
        .isEqualTo("SEANCE_INTROUVABLE");
    JsonNode apres = seance(DEMAIN, sixiemeA, "08:00");
    assertThat(apres.path("statut").asText()).isEqualTo("ANNULEE");
    assertThat(apres.path("remplacantId").isNull()).isTrue();
  }

  @Test
  void unEnseignantDeBNEstPasRemplacantDansA() throws Exception {
    JsonNode s = seance(DEMAIN, sixiemeA, "15:00");
    Reponse r =
        envoyer(
            HttpMethod.PUT,
            DIRECTEUR_A,
            "/api/v1/seances/" + s.path("id").asText() + "/remplacant",
            s,
            corps("remplacantId", ENSEIGNANT_B));
    assertThat(r.code()).isEqualTo("ROLE_REQUIS");
  }

  @Test
  void lAnnulationEnMasseDeBNeTouchePasA() throws Exception {
    Reponse classe =
        post(
            DIRECTEUR_B,
            B,
            "/api/v1/seances/annulations",
            corps(
                "date",
                DEMAIN.toString(),
                "portee",
                "CLASSE",
                "classeId",
                sixiemeA,
                "motif",
                "Intrusion"));
    assertThat(classe.code()).isEqualTo("CLASSE_INTROUVABLE");
    Reponse enseignant =
        post(
            DIRECTEUR_B,
            B,
            "/api/v1/seances/annulations",
            corps(
                "date",
                DEMAIN.toString(),
                "portee",
                "ENSEIGNANT",
                "enseignantId",
                ENSEIGNANT,
                "motif",
                "Intrusion"));
    assertThat(enseignant.code()).isEqualTo("ENSEIGNANT_INTROUVABLE");
    Reponse ecole =
        post(
            DIRECTEUR_B,
            B,
            "/api/v1/seances/annulations",
            corps("date", DEMAIN.toString(), "portee", "ECOLE", "motif", "Grève"));
    assertThat(ecole.statut()).as(ecole.corps().toString()).isEqualTo(200);
    assertThat(ecole.corps().path("seances").asInt()).isZero();
    assertThat(seances(DIRECTEUR_A, DEMAIN))
        .isNotEmpty()
        .allSatisfy(x -> assertThat(x.path("statut").asText()).isEqualTo("PREVUE"));
  }

  @Test
  void lesJoursNonTravaillesDeBNeTouchentPasA() throws Exception {
    Reponse a =
        post(
            DIRECTEUR_A,
            A,
            "/api/v1/jours-non-travailles",
            corps("date", DEMAIN.plusDays(1).toString(), "motif", "Korité"));
    assertThat(a.statut()).as(a.corps().toString()).isEqualTo(201);
    Reponse b =
        post(
            DIRECTEUR_B,
            B,
            "/api/v1/jours-non-travailles",
            corps("date", DEMAIN.toString(), "motif", "Tabaski"));
    assertThat(b.statut()).as(b.corps().toString()).isEqualTo(201);

    assertThat(get(DIRECTEUR_A, A, "/api/v1/jours-non-travailles").corps())
        .singleElement()
        .satisfies(
            j -> assertThat(j.path("date").asText()).isEqualTo(DEMAIN.plusDays(1).toString()));
    assertThat(get(DIRECTEUR_B, B, "/api/v1/jours-non-travailles").corps())
        .singleElement()
        .satisfies(j -> assertThat(j.path("date").asText()).isEqualTo(DEMAIN.toString()));
    assertThat(seances(DIRECTEUR_A, DEMAIN))
        .isNotEmpty()
        .allSatisfy(x -> assertThat(x.path("statut").asText()).isEqualTo("PREVUE"));
  }

  @Test
  void laDirectionDeBNeRegleNiNeVoitLAppelDesCyclesDeA() throws Exception {
    JsonNode cycle = null;
    for (JsonNode c : get(DIRECTEUR_A, A, "/api/v1/cycles").corps()) {
      if ("ELEMENTAIRE".equals(c.path("code").asText())) {
        cycle = c;
      }
    }
    Reponse r =
        put(
            DIRECTEUR_B,
            B,
            "/api/v1/cycles/" + elementaire + "/appel",
            cycle.path("version").asInt(),
            corps("modeAppel", "SEANCE"));
    assertThat(r.statut()).isEqualTo(404);
    assertThat(r.code()).isEqualTo("CYCLE_INTROUVABLE");
    assertThat(get(DIRECTEUR_B, B, "/api/v1/cycles").corps())
        .noneSatisfy(c -> assertThat(c.path("id").asText()).isEqualTo(elementaire.toString()));
    for (JsonNode c : get(DIRECTEUR_A, A, "/api/v1/cycles").corps()) {
      if (elementaire.toString().equals(c.path("id").asText())) {
        assertThat(c.path("modeAppel").asText()).isEqualTo("DEMI_JOURNEE");
      }
    }
  }

  /** Requête dans l'école B, avec corps et If-Match (version de la séance lue dans A). */
  private Reponse envoyerB(HttpMethod methode, UUID qui, String url, JsonNode seance, Object corps)
      throws Exception {
    var requete =
        MockMvcRequestBuilders.request(methode, url)
            .header("If-Match", "\"" + seance.path("version").asInt() + "\"");
    if (corps != null) {
      requete.contentType(MediaType.APPLICATION_JSON).content(JSON.writeValueAsString(corps));
    }
    return executer(requete, qui, B);
  }
}
