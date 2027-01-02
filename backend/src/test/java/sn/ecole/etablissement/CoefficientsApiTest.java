package sn.ecole.etablissement;

import static org.assertj.core.api.Assertions.assertThat;
import static sn.ecole.Fixtures.CENSEUR_A;
import static sn.ecole.Fixtures.COMPTABLE_A;
import static sn.ecole.Fixtures.DIRECTEUR_A;
import static sn.ecole.Fixtures.DIRECTEUR_B;
import static sn.ecole.Fixtures.ELEVE_A;
import static sn.ecole.Fixtures.ENSEIGNANT_A_PARENT_B;
import static sn.ecole.Fixtures.PARENT_A;
import static sn.ecole.Fixtures.SECRETARIAT_A;
import static sn.ecole.Fixtures.SURVEILLANT_A;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

/** Coefficients et barèmes : grilles par niveau et série, saisie, droits, versions, isolement. */
class CoefficientsApiTest extends TestEtablissement {

  private static final String URL = "/api/v1/coefficients";

  private JsonNode grille(UUID qui, UUID ecole, String niveau, String serie) throws Exception {
    for (JsonNode g : get(qui, ecole, URL).corps()) {
      if (niveau.equals(g.path("niveau").asText())
          && (serie == null
              ? g.path("serie").isMissingNode() || g.path("serie").isNull()
              : serie.equals(g.path("serie").asText()))) {
        return g;
      }
    }
    throw new AssertionError("Grille introuvable : " + niveau + " " + serie);
  }

  private JsonNode tleS2() throws Exception {
    return grille(DIRECTEUR_A, A, "Tle", "S2");
  }

  private static JsonNode ligne(JsonNode grille, String code) {
    for (JsonNode l : grille.path("lignes")) {
      if (code.equals(l.path("code").asText())) {
        return l;
      }
    }
    throw new AssertionError("Matière absente : " + code);
  }

  private static Map<String, Object> valeur(JsonNode grille, String code, Object valeur) {
    return corps("matiereId", ligne(grille, code).path("matiereId").asText(), "valeur", valeur);
  }

  private Reponse definir(UUID qui, UUID ecole, JsonNode grille, List<?> valeurs) throws Exception {
    return put(
        qui,
        ecole,
        "/api/v1/niveaux/" + grille.path("niveauId").asText() + "/coefficients",
        grille.path("version").asInt(),
        corps(
            "serieId",
            grille.path("serieId").isTextual() ? grille.path("serieId").asText() : null,
            "valeurs",
            valeurs));
  }

  @Test
  void uneGrilleParNiveauEtParSerieVideAuDepart() throws Exception {
    List<String> noms = new ArrayList<>();
    for (JsonNode g : get(SECRETARIAT_A, A, URL).corps()) {
      assertThat(g.path("version").asInt()).isEqualTo(-1);
      assertThat(g.path("total").asInt()).isZero();
      noms.add((g.path("niveau").asText() + " " + g.path("serie").asText("")).strip());
    }
    assertThat(noms).startsWith("CI", "CP", "CE1").contains("6e", "2nde L", "2nde S", "Tle S2");
    assertThat(noms).hasSize(22);
    assertThat(grille(DIRECTEUR_A, A, "CE1", null).path("mode").asText()).isEqualTo("BAREME");
    assertThat(tleS2().path("mode").asText()).isEqualTo("COEFFICIENT");
    // La philosophie n'est enseignée qu'au secondaire.
    assertThat(ligne(tleS2(), "PHILO").path("libelle").asText()).isEqualTo("Philosophie");
    assertThat(grille(DIRECTEUR_A, A, "6e", null).path("lignes"))
        .noneMatch(l -> "PHILO".equals(l.path("code").asText()));
  }

  @Test
  void lesCoefficientsDUneSerieSeSaisissentEtSeCorrigent() throws Exception {
    JsonNode vide = tleS2();
    Reponse r =
        definir(
            CENSEUR_A,
            A,
            vide,
            List.of(valeur(vide, "MATHS", 5), valeur(vide, "SVT", 6), valeur(vide, "PHILO", 2.5)));
    assertThat(r.statut()).as(r.corps().toString()).isEqualTo(200);
    JsonNode saisie = tleS2();
    assertThat(saisie.path("version").asInt()).isZero();
    assertThat(saisie.path("total").decimalValue()).isEqualByComparingTo("13.5");
    assertThat(ligne(saisie, "MATHS").path("valeur").decimalValue()).isEqualByComparingTo("5");
    assertThat(ligne(saisie, "ANG").path("valeur").isNumber()).isFalse();
    // Les autres séries ne changent pas.
    assertThat(grille(DIRECTEUR_A, A, "Tle", "S1").path("version").asInt()).isEqualTo(-1);

    Reponse corrigee =
        definir(
            DIRECTEUR_A, A, saisie, List.of(valeur(saisie, "MATHS", 8), valeur(saisie, "ANG", 2)));
    assertThat(corrigee.corps().path("total").decimalValue()).isEqualByComparingTo("10");
    assertThat(ligne(tleS2(), "SVT").path("valeur").isNumber()).isFalse();
    // Une matière retirée peut revenir.
    JsonNode relue = tleS2();
    assertThat(definir(DIRECTEUR_A, A, relue, List.of(valeur(relue, "SVT", 6))).statut())
        .isEqualTo(200);
    assertThat(
            superUtilisateur()
                .queryForList(
                    "SELECT details::text FROM ecole.journal_audit"
                        + " WHERE action = 'COEFFICIENTS_MODIFIES' ORDER BY cree_le DESC LIMIT 1",
                    String.class))
        .singleElement()
        .asString()
        .contains("avant", "apres", "MATHS", "SVT");
  }

  @Test
  void lesBaremesDeLElementaireDepassentVingt() throws Exception {
    JsonNode ce1 = grille(DIRECTEUR_A, A, "CE1", null);
    Reponse r =
        definir(DIRECTEUR_A, A, ce1, List.of(valeur(ce1, "MATHS", 60), valeur(ce1, "AP", 10)));
    assertThat(r.statut()).as(r.corps().toString()).isEqualTo(200);
    assertThat(r.corps().path("total").decimalValue()).isEqualByComparingTo("70");
  }

  @Test
  void uneSaisieFausseEstRefusee() throws Exception {
    JsonNode s2 = tleS2();
    for (Object fausse : List.of(0, -1, 21, 1.234)) {
      assertThat(definir(DIRECTEUR_A, A, s2, List.of(valeur(s2, "MATHS", fausse))).code())
          .isEqualTo("COEFFICIENT_INVALIDE");
    }
    JsonNode ce1 = grille(DIRECTEUR_A, A, "CE1", null);
    assertThat(definir(DIRECTEUR_A, A, s2, List.of(valeur(ce1, "LC", 2))).code())
        .isEqualTo("MATIERE_HORS_CYCLE");
    assertThat(
            definir(DIRECTEUR_A, A, s2, List.of(valeur(s2, "SVT", 2), valeur(s2, "SVT", 3))).code())
        .isEqualTo("MATIERE_EN_DOUBLE");
    String url = "/api/v1/niveaux/" + s2.path("niveauId").asText() + "/coefficients";
    assertThat(put(DIRECTEUR_A, A, url, -1, corps("valeurs", List.of())).code())
        .isEqualTo("SERIE_REQUISE");
    String serieL = grille(DIRECTEUR_A, A, "2nde", "L").path("serieId").asText();
    assertThat(put(DIRECTEUR_A, A, url, -1, corps("serieId", serieL, "valeurs", List.of())).code())
        .isEqualTo("SERIE_INVALIDE");
  }

  @Test
  void leSecretariatNeRetirePasUneMatiereQuiAUnCoefficient() throws Exception {
    JsonNode s2 = tleS2();
    definir(DIRECTEUR_A, A, s2, List.of(valeur(s2, "ESP", 2)));
    String id = ligne(s2, "ESP").path("matiereId").asText();
    String url = "/api/v1/matieres/" + id;
    assertThat(delete(SECRETARIAT_A, A, url).code()).isEqualTo("MATIERE_NOTEE");
    assertThat(put(SECRETARIAT_A, A, url, 0, espagnol("MOYEN")).code()).isEqualTo("MATIERE_NOTEE");
    // Quitter un cycle où elle n'est pas notée reste possible, comme la renommer.
    Reponse r = put(SECRETARIAT_A, A, url, 0, espagnol("SECONDAIRE"));
    assertThat(r.statut()).as(r.corps().toString()).isEqualTo(200);
    JsonNode saisie = tleS2();
    assertThat(saisie.path("total").decimalValue()).isEqualByComparingTo("2");
    // Le coefficient retiré, elle se supprime.
    definir(DIRECTEUR_A, A, saisie, List.of());
    assertThat(delete(SECRETARIAT_A, A, url).statut()).isEqualTo(204);
  }

  private static Object espagnol(String cycle) {
    return corps(
        "code", "ESP", "libelle", "Espagnol", "cycles", List.of(cycle), "ordre", 90, "actif", true);
  }

  @Test
  void uneVersionPerimeeEstRefusee() throws Exception {
    JsonNode vide = tleS2();
    definir(DIRECTEUR_A, A, vide, List.of(valeur(vide, "MATHS", 5)));
    assertThat(definir(CENSEUR_A, A, vide, List.of(valeur(vide, "MATHS", 4))).code())
        .isEqualTo("CONFLIT_VERSION");
  }

  @Test
  void seulsLaDirectionEtLeCenseurEcrivent() throws Exception {
    JsonNode s2 = tleS2();
    for (UUID qui :
        List.of(
            SECRETARIAT_A, SURVEILLANT_A, COMPTABLE_A, ENSEIGNANT_A_PARENT_B, PARENT_A, ELEVE_A)) {
      assertThat(definir(qui, A, s2, List.of()).code()).isEqualTo("ACCES_REFUSE");
    }
    assertThat(get(PARENT_A, A, URL).code()).isEqualTo("ACCES_REFUSE");
    assertThat(get(ELEVE_A, A, URL).code()).isEqualTo("ACCES_REFUSE");
    assertThat(get(ENSEIGNANT_A_PARENT_B, B, URL).code()).isEqualTo("ACCES_REFUSE");
  }

  @Test
  void lEcoleBNeVoitNiNeChangeLesCoefficientsDeA() throws Exception {
    JsonNode deA = tleS2();
    definir(DIRECTEUR_A, A, deA, List.of(valeur(deA, "MATHS", 5)));
    JsonNode deB = grille(DIRECTEUR_B, B, "Tle", "S2");
    assertThat(deB.path("version").asInt()).isEqualTo(-1);
    assertThat(definir(DIRECTEUR_B, B, deA, List.of()).code()).isEqualTo("NIVEAU_INTROUVABLE");
    assertThat(definir(DIRECTEUR_B, B, deB, List.of(valeur(deA, "MATHS", 3))).code())
        .isEqualTo("MATIERE_HORS_CYCLE");
    assertThat(ligne(tleS2(), "MATHS").path("valeur").decimalValue()).isEqualByComparingTo("5");
  }
}
