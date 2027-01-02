package sn.ecole.viescolaire;

import static org.assertj.core.api.Assertions.assertThat;
import static sn.ecole.Fixtures.CENSEUR_A;
import static sn.ecole.Fixtures.COMPTABLE_A;
import static sn.ecole.Fixtures.DIRECTEUR_A;
import static sn.ecole.Fixtures.ELEVE_A;
import static sn.ecole.Fixtures.PARENT_A;
import static sn.ecole.Fixtures.SECRETARIAT_A;
import static sn.ecole.Fixtures.SURVEILLANT_A;

import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import sn.ecole.Fixtures;
import tools.jackson.databind.JsonNode;

/**
 * Suivi des appels par la vie scolaire : état de chaque séance, absents du jour, appel fait à la
 * place de l'enseignant, correction motivée les jours suivants, contacts des absents, cycles du
 * surveillant (collège) et isolement des écoles. L'horloge est au mercredi 4 novembre 2026, 10 h.
 */
class SuiviAppelsApiTest extends TestAppels {

  private static String appels(LocalDate date) {
    return "/api/v1/appels?date=" + date;
  }

  private static String contacts(UUID inscription, LocalDate date) {
    return "/api/v1/appels/absents/" + inscription + "/contacts?date=" + date;
  }

  private static JsonNode appel(JsonNode suivi, JsonNode seance) {
    for (JsonNode a : suivi.path("appels")) {
      if (a.path("seanceId").asText().equals(seance.path("id").asText())) {
        return a;
      }
    }
    throw new AssertionError("Séance absente du suivi : " + suivi);
  }

  private Map<String, Object> awaAbsenteBintaEnRetard() {
    return saisie(
        List.of(ligne(awa, "ABSENT", null), ligne(binta, "RETARD", "08:20"), present(cheikh)));
  }

  private static Map<String, Object> avecMotif(Map<String, Object> saisie, String motif) {
    saisie.put("motif", motif);
    return saisie;
  }

  /** Rattache un responsable fictif à l'élève de cette inscription et renvoie l'id du lien. */
  private UUID responsable(UUID inscription, String prenoms, String telephone, boolean urgence)
      throws Exception {
    UUID eleve =
        superUtilisateur()
            .queryForObject(
                "SELECT eleve_id FROM ecole.inscription WHERE id = ?", UUID.class, inscription);
    Reponse r =
        post(
            DIRECTEUR_A,
            A,
            "/api/v1/responsables",
            corps("prenoms", prenoms, "nom", "Parent-Fictif", "telephone", telephone));
    assertThat(r.statut()).as(r.corps().toString()).isEqualTo(201);
    Reponse lien =
        post(
            DIRECTEUR_A,
            A,
            "/api/v1/eleves/" + eleve + "/responsables",
            corps(
                "responsableId",
                r.id(),
                "type",
                "MERE",
                "responsableLegal",
                true,
                "payeur",
                false,
                "contactUrgence",
                urgence,
                "autoriseRecuperer",
                true,
                "recoitNotifications",
                true));
    assertThat(lien.statut()).as(lien.corps().toString()).isEqualTo(201);
    return lien.id();
  }

  @Test
  void leSuiviMontreOuEnEstChaqueAppelEtLesElevesSignales() throws Exception {
    JsonNode maths = seance(JOUR, sixiemeA, "08:00");
    JsonNode svtDuJour = seance(JOUR, sixiemeA, "10:00");
    JsonNode avant = get(CENSEUR_A, A, "/api/v1/appels").corps();
    assertThat(avant.path("date").asText()).isEqualTo(JOUR.toString());
    assertThat(appel(avant, maths).path("etat").asText()).isEqualTo("EN_RETARD");
    assertThat(appel(avant, svtDuJour).path("etat").asText()).isEqualTo("A_FAIRE");
    assertThat(appel(avant, maths).path("enseignant").asText()).isNotBlank();
    assertThat(avant.path("eleves")).isEmpty();

    faire(ENSEIGNANT, maths, awaAbsenteBintaEnRetard());
    faire(
        COLLEGUE,
        svtDuJour,
        saisie(List.of(ligne(awa, "ABSENT", null), present(binta), present(cheikh))));
    Reponse r = get(DIRECTEUR_A, A, appels(JOUR));
    JsonNode suivi = r.corps();
    assertThat(r.brut().getHeader("Cache-Control")).contains("no-store");
    assertThat(appel(suivi, maths).path("etat").asText()).isEqualTo("FAIT");
    assertThat(appel(suivi, maths).path("absents").asInt()).isEqualTo(1);
    assertThat(appel(suivi, maths).path("retards").asInt()).isEqualTo(1);
    // Une ligne par élève, avec toutes ses séances.
    assertThat(suivi.path("eleves"))
        .extracting(e -> e.path("inscriptionId").asText())
        .containsExactly(awa.toString(), binta.toString());
    JsonNode deAwa = suivi.path("eleves").get(0);
    assertThat(deAwa.path("classe").asText()).isEqualTo("6E A");
    assertThat(deAwa.path("seances"))
        .extracting(s -> s.path("statut").asText())
        .containsExactly("ABSENT", "ABSENT");

    // Une séance annulée après l'appel ne signale plus personne.
    assertThat(annuler(DIRECTEUR_A, svtDuJour, corps("motif", "Panne")).statut()).isEqualTo(200);
    JsonNode apres = get(DIRECTEUR_A, A, appels(JOUR)).corps();
    assertThat(appel(apres, svtDuJour).path("etat").asText()).isEqualTo("ANNULE");
    assertThat(appel(apres, svtDuJour).path("absents").asInt()).isZero();
    assertThat(apres.path("eleves").get(0).path("seances")).hasSize(1);

    assertThat(get(DIRECTEUR_A, A, appels(DEMAIN)).corps().path("appels")).isEmpty();
  }

  @Test
  void leSurveillantNeSuitQueSesCycles() throws Exception {
    UUID penda = inscrire("Penda", "Alpha-Fictif", ciA);
    JsonNode matinDuCi = seance(JOUR, ciA, "08:00");
    JsonNode maths = seance(JOUR, sixiemeA, "08:00");
    Map<String, Object> pendaAbsente = saisie(List.of(ligne(penda, "ABSENT", null)));
    faire(MAITRE, matinDuCi, pendaAbsente);

    JsonNode suivi = get(SURVEILLANT_A, A, appels(JOUR)).corps();
    assertThat(suivi.path("appels"))
        .isNotEmpty()
        .allSatisfy(a -> assertThat(a.path("codeCycle").asText()).isEqualTo("MOYEN"));
    assertThat(suivi.path("eleves")).isEmpty();
    assertThat(get(SURVEILLANT_A, A, url(maths)).statut()).isEqualTo(200);
    assertThat(get(SURVEILLANT_A, A, url(matinDuCi)).code()).isEqualTo("HORS_PERIMETRE");
    assertThat(faire(SURVEILLANT_A, matinDuCi, pendaAbsente).code()).isEqualTo("HORS_PERIMETRE");
    assertThat(corriger(SURVEILLANT_A, matinDuCi, matinDuCi, pendaAbsente).code())
        .isEqualTo("HORS_PERIMETRE");
    assertThat(get(SURVEILLANT_A, A, contacts(penda, JOUR)).code()).isEqualTo("HORS_PERIMETRE");
    assertThat(get(CENSEUR_A, A, contacts(penda, JOUR)).statut()).isEqualTo(200);
  }

  @Test
  void leSurveillantFaitLAppelALaPlaceDeLEnseignant() throws Exception {
    JsonNode maths = seance(JOUR, sixiemeA, "08:00");
    Reponse r = faire(SURVEILLANT_A, maths, awaAbsenteBintaEnRetard());
    assertThat(r.statut()).as(r.corps().toString()).isEqualTo(200);
    assertThat(r.corps().path("faitPar").asText()).isNotBlank();
    assertThat(r.corps().path("motifRequis").asBoolean()).isFalse();
    assertThat(r.corps().path("corrections")).isEmpty();
    assertThat(superUtilisateur().queryForObject("SELECT fait_par FROM ecole.appel", UUID.class))
        .isEqualTo(SURVEILLANT_A);
    assertThat(journal("APPEL_FAIT", maths))
        .singleElement()
        .satisfies(d -> assertThat(d).contains("\"vieScolaire\": true"));
    // L'enseignant le voit et peut encore le corriger le jour même.
    Reponse corrige = corriger(ENSEIGNANT, maths, r.corps(), tousPresents());
    assertThat(corrige.statut()).as(corrige.corps().toString()).isEqualTo(200);
    assertThat(compter("correction_tardive")).isZero();
  }

  @Test
  void lesJoursSuivantsLaVieScolaireCorrigeAvecUnMotif() throws Exception {
    JsonNode maths = seance(JOUR, sixiemeA, "08:00");
    JsonNode fait = faire(ENSEIGNANT, maths, awaAbsenteBintaEnRetard()).corps();
    horloge.avancer(Duration.ofDays(1));

    JsonNode lue = get(SURVEILLANT_A, A, url(maths)).corps();
    assertThat(lue.path("modifiable").asBoolean()).isTrue();
    assertThat(lue.path("motifRequis").asBoolean()).isTrue();
    assertThat(corriger(SURVEILLANT_A, maths, fait, tousPresents()).code())
        .isEqualTo("MOTIF_REQUIS");
    assertThat(corriger(SURVEILLANT_A, maths, fait, avecMotif(tousPresents(), " ")).code())
        .isEqualTo("MOTIF_REQUIS");
    assertThat(
            corriger(ENSEIGNANT, maths, fait, avecMotif(tousPresents(), "Je me suis trompé"))
                .code())
        .isEqualTo("APPEL_CLOS");

    Reponse r =
        corriger(SURVEILLANT_A, maths, fait, avecMotif(tousPresents(), "Élève à l'infirmerie"));
    assertThat(r.statut()).as(r.corps().toString()).isEqualTo(200);
    assertThat(statuts(r.corps())).containsOnly("PRESENT");
    assertThat(r.corps().path("corrections")).hasSize(1);
    JsonNode correction = r.corps().path("corrections").get(0);
    assertThat(correction.path("motif").asText()).isEqualTo("Élève à l'infirmerie");
    assertThat(correction.path("par").asText()).isNotBlank();
    // Le motif, texte libre, ne va ni au journal ni à l'enseignant.
    assertThat(journal("APPEL_CORRIGE", maths))
        .singleElement()
        .satisfies(d -> assertThat(d).contains(awa.toString()).doesNotContain("infirmerie"));
    assertThat(get(ENSEIGNANT, A, url(maths)).corps().path("corrections")).isEmpty();
  }

  @Test
  void unAppelOublieSeFaitLeLendemainAvecUnMotif() throws Exception {
    JsonNode maths = seance(JOUR, sixiemeA, "08:00");
    horloge.avancer(Duration.ofDays(1));
    assertThat(appel(get(SURVEILLANT_A, A, appels(JOUR)).corps(), maths).path("etat").asText())
        .isEqualTo("NON_FAIT");
    assertThat(faire(SURVEILLANT_A, maths, tousPresents()).code()).isEqualTo("MOTIF_REQUIS");
    assertThat(compter("appel")).isZero();
    Reponse r = faire(SURVEILLANT_A, maths, avecMotif(awaAbsenteBintaEnRetard(), "Liste papier"));
    assertThat(r.statut()).as(r.corps().toString()).isEqualTo(200);
    assertThat(compter("correction_tardive")).isEqualTo(1);
  }

  @Test
  void seuleLaDirectionGenereUneJourneePassee() throws Exception {
    horloge.avancer(Duration.ofDays(1));
    assertThat(get(SURVEILLANT_A, A, appels(JOUR)).corps().path("appels")).isEmpty();
    assertThat(get(CENSEUR_A, A, appels(JOUR)).corps().path("appels")).isNotEmpty();
    assertThat(get(SURVEILLANT_A, A, appels(JOUR)).corps().path("appels")).isNotEmpty();
  }

  @Test
  void lesContactsSontReservesAuxElevesSignales() throws Exception {
    responsable(awa, "Seconde", "771234502", false);
    UUID retire = responsable(awa, "Écarté", "771234503", true);
    responsable(awa, "Urgence", "771234501", true);
    superUtilisateur()
        .update(
            "UPDATE ecole.lien_parental SET acces_espace_parent = false,"
                + " recoit_notifications = false WHERE id = ?",
            retire);
    // Personne n'est encore signalé.
    assertThat(get(SURVEILLANT_A, A, contacts(awa, JOUR)).code()).isEqualTo("HORS_PERIMETRE");
    JsonNode maths = seance(JOUR, sixiemeA, "08:00");
    faire(ENSEIGNANT, maths, awaAbsenteBintaEnRetard());

    JsonNode lus = get(SURVEILLANT_A, A, contacts(awa, JOUR)).corps();
    assertThat(lus)
        .extracting(c -> c.path("telephone").asText())
        .containsExactly("+221771234501", "+221771234502");
    assertThat(get(SURVEILLANT_A, A, contacts(cheikh, JOUR)).code()).isEqualTo("HORS_PERIMETRE");
    assertThat(
            superUtilisateur()
                .queryForList(
                    "SELECT details::text FROM ecole.journal_audit"
                        + " WHERE action = 'CONTACTS_ABSENT_LUS' AND id_cible = ?",
                    String.class,
                    awa))
        .singleElement()
        .satisfies(d -> assertThat(d).doesNotContain("77", "Fictif"));
  }

  @Test
  void lesAutresRolesNeSuiventPasLesAppels() throws Exception {
    for (UUID qui : List.of(ENSEIGNANT, SECRETARIAT_A, COMPTABLE_A, PARENT_A, ELEVE_A)) {
      assertThat(get(qui, A, appels(JOUR)).code()).isEqualTo("ACCES_REFUSE");
      assertThat(get(qui, A, contacts(awa, JOUR)).code()).isEqualTo("ACCES_REFUSE");
    }
  }

  @Test
  void laDirectionDeLEcoleBNeVoitRienDeA() throws Exception {
    Fixtures.appartenance(superUtilisateur(), B, DIRECTEUR_A, "DIRECTEUR");
    JsonNode maths = seance(JOUR, sixiemeA, "08:00");
    faire(ENSEIGNANT, maths, awaAbsenteBintaEnRetard());
    JsonNode suivi = get(DIRECTEUR_A, B, appels(JOUR)).corps();
    assertThat(suivi.path("appels")).isEmpty();
    assertThat(suivi.path("eleves")).isEmpty();
    assertThat(get(DIRECTEUR_A, B, url(maths)).code()).isEqualTo("HORS_PERIMETRE");
    assertThat(faire(DIRECTEUR_A, B, maths, UUID.randomUUID(), tousPresents()).code())
        .isEqualTo("HORS_PERIMETRE");
    assertThat(put(DIRECTEUR_A, B, url(maths), 0, tousPresents()).code())
        .isEqualTo("HORS_PERIMETRE");
    assertThat(get(DIRECTEUR_A, B, contacts(awa, JOUR)).code()).isEqualTo("HORS_PERIMETRE");
  }

  @Test
  void lesContactsSeFermentApresSeptJoursOuQuandLEleveQuitteLEcole() throws Exception {
    responsable(awa, "Urgence", "771234501", true);
    JsonNode maths = seance(JOUR, sixiemeA, "08:00");
    faire(ENSEIGNANT, maths, awaAbsenteBintaEnRetard());
    horloge.avancer(Duration.ofDays(7));
    assertThat(get(SURVEILLANT_A, A, contacts(awa, JOUR)).corps()).hasSize(1);
    superUtilisateur()
        .update(
            "UPDATE ecole.inscription SET statut = 'TRANSFERE', date_sortie = ? WHERE id = ?",
            DEMAIN,
            awa);
    assertThat(get(SURVEILLANT_A, A, contacts(awa, JOUR)).corps()).isEmpty();
    horloge.avancer(Duration.ofDays(1));
    assertThat(get(DIRECTEUR_A, A, contacts(awa, JOUR)).code()).isEqualTo("HORS_PERIMETRE");
  }

  @Test
  void horsDeLAnneeEnCoursIlNYARienASuivre() throws Exception {
    LocalDate avant = RENTREE.minusYears(1);
    assertThat(get(DIRECTEUR_A, A, appels(avant)).corps().path("appels")).isEmpty();
  }

  @Test
  void unSecondRoleNElargitPasLesCyclesDuSurveillant() throws Exception {
    Fixtures.appartenance(superUtilisateur(), A, SURVEILLANT_A, "SECRETARIAT");
    JsonNode matinDuCi = seance(JOUR, ciA, "08:00");
    assertThat(get(SURVEILLANT_A, A, url(matinDuCi)).code()).isEqualTo("HORS_PERIMETRE");
    assertThat(get(SURVEILLANT_A, A, appels(JOUR)).corps().path("appels"))
        .allSatisfy(a -> assertThat(a.path("codeCycle").asText()).isEqualTo("MOYEN"));
  }
}
