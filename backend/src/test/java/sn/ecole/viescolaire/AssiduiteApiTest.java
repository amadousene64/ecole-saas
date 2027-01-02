package sn.ecole.viescolaire;

import static org.assertj.core.api.Assertions.assertThat;
import static sn.ecole.Fixtures.CENSEUR_A;
import static sn.ecole.Fixtures.COMPTABLE_A;
import static sn.ecole.Fixtures.DIRECTEUR_A;
import static sn.ecole.Fixtures.DIRECTEUR_B;
import static sn.ecole.Fixtures.ELEVE_A;
import static sn.ecole.Fixtures.PARENT_A;
import static sn.ecole.Fixtures.SECRETARIAT_A;
import static sn.ecole.Fixtures.SURVEILLANT_A;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import sn.ecole.Fixtures;
import sn.ecole.emploidutemps.SeancesAnnulees;
import tools.jackson.databind.JsonNode;

/**
 * Assiduité d'un élève : totaux, droits, isolement, et absences qui cessent de compter quand la
 * séance est annulée, la journée non travaillée ou devenue fériée après l'appel (#97). L'horloge
 * est au mercredi 4 novembre 2026, 10 h.
 */
@RecordApplicationEvents
class AssiduiteApiTest extends TestAppels {

  private JsonNode mathsDuJour;
  private JsonNode svtDuJour;

  /** Awa absente à 8 h et à 10 h, Binta en retard de 20 minutes à 8 h. */
  @BeforeEach
  void appelsDuJour() throws Exception {
    mathsDuJour = seance(JOUR, sixiemeA, "08:00");
    svtDuJour = seance(JOUR, sixiemeA, "10:00");
    assertThat(
            faire(
                    ENSEIGNANT,
                    mathsDuJour,
                    saisie(
                        List.of(
                            ligne(awa, "ABSENT", null),
                            ligne(binta, "RETARD", "08:20"),
                            present(cheikh))))
                .statut())
        .isEqualTo(200);
    assertThat(
            faire(
                    COLLEGUE,
                    svtDuJour,
                    saisie(List.of(ligne(awa, "ABSENT", null), present(binta), present(cheikh))))
                .statut())
        .isEqualTo(200);
  }

  private String url(UUID inscription) {
    return "/api/v1/eleves/" + eleve(inscription) + "/assiduite";
  }

  private UUID eleve(UUID inscription) {
    return superUtilisateur()
        .queryForObject(
            "SELECT eleve_id FROM ecole.inscription WHERE id = ?", UUID.class, inscription);
  }

  private JsonNode assiduite(UUID inscription) throws Exception {
    Reponse r = get(CENSEUR_A, A, url(inscription));
    assertThat(r.statut()).as(r.corps().toString()).isEqualTo(200);
    assertThat(r.brut().getHeader("Cache-Control")).contains("no-store");
    return r.corps();
  }

  private static void sansAbsence(JsonNode assiduite) {
    assertThat(assiduite.path("absences").asInt()).isZero();
    assertThat(assiduite.path("minutesAbsence").asInt()).isZero();
    assertThat(assiduite.path("demiJourneesAbsence").asInt()).isZero();
    assertThat(assiduite.path("seances")).isEmpty();
  }

  @Test
  void lesTotauxEtLesSeances() throws Exception {
    JsonNode deAwa = assiduite(awa);
    assertThat(deAwa.path("absences").asInt()).isEqualTo(2);
    assertThat(deAwa.path("demiJourneesAbsence").asInt()).isEqualTo(1);
    assertThat(deAwa.path("seances"))
        .extracting(s -> s.path("debut").asText().substring(0, 5))
        .containsExactly("10:00", "08:00");
    assertThat(deAwa.path("seances").get(1).path("matiere").asText()).isNotBlank();

    JsonNode deBinta = assiduite(binta);
    assertThat(deBinta.path("retards").asInt()).isEqualTo(1);
    assertThat(deBinta.path("minutesRetard").asInt()).isEqualTo(20);
    assertThat(deBinta.path("demiJourneesAbsence").asInt()).isZero();

    sansAbsence(assiduite(cheikh));
  }

  @Test
  void uneSeanceAnnuleeApresLAppelNeComptePlus() throws Exception {
    assertThat(annuler(DIRECTEUR_A, svtDuJour, corps("motif", "Panne")).statut()).isEqualTo(200);
    JsonNode deAwa = assiduite(awa);
    assertThat(deAwa.path("absences").asInt()).isEqualTo(1);
    assertThat(deAwa.path("minutesAbsence").asInt()).isEqualTo(120);
    assertThat(deAwa.path("seances")).hasSize(1);
  }

  @Test
  void unJourNonTravailleEffaceLesAbsencesDuJour() throws Exception {
    Reponse r =
        post(
            DIRECTEUR_A,
            A,
            "/api/v1/jours-non-travailles",
            corps("date", JOUR.toString(), "motif", "Tamkharit (décret)"));
    assertThat(r.statut()).as(r.corps().toString()).isEqualTo(201);
    sansAbsence(assiduite(awa));
    sansAbsence(assiduite(binta));
  }

  @Test
  void unFerieAjouteApresLAppelEffaceLesAbsencesEtPublieLEvenement(ApplicationEvents evenements)
      throws Exception {
    Reponse ferie =
        post(
            DIRECTEUR_A,
            A,
            "/api/v1/annees-scolaires/" + annee + "/calendrier",
            corps(
                "type",
                "FERIE",
                "libelle",
                "Fête décrétée",
                "dateDebut",
                JOUR.toString(),
                "dateFin",
                JOUR.toString()));
    assertThat(ferie.statut()).as(ferie.corps().toString()).isEqualTo(201);
    sansAbsence(assiduite(awa));
    List<SeancesAnnulees> publies = evenements.stream(SeancesAnnulees.class).toList();
    assertThat(publies).hasSize(1);
    assertThat(publies.getFirst().date()).isEqualTo(JOUR);
    assertThat(publies.getFirst().jourNonTravaille()).isTrue();
    assertThat(publies.getFirst().seances())
        .contains(
            UUID.fromString(mathsDuJour.path("id").asText()),
            UUID.fromString(svtDuJour.path("id").asText()));
    // L'appel fait reste en base : rien n'est perdu, il ne compte plus.
    assertThat(compter("appel")).isEqualTo(2);
  }

  @Test
  void seulsLaDirectionEtLeCenseurLisentLAssiduite() throws Exception {
    assertThat(get(DIRECTEUR_A, A, url(awa)).statut()).isEqualTo(200);
    for (UUID qui :
        List.of(SECRETARIAT_A, COMPTABLE_A, SURVEILLANT_A, ENSEIGNANT, PARENT_A, ELEVE_A)) {
      assertThat(get(qui, A, url(awa)).code()).isEqualTo("ACCES_REFUSE");
    }
  }

  @Test
  void laDirectionDeLEcoleBNeVoitPasLesElevesDeA() throws Exception {
    creerEtOuvrirAnnee(DIRECTEUR_B, B);
    // Même réponse pour un élève de A et pour un élève qui n'existe pas.
    assertThat(get(DIRECTEUR_B, B, url(awa)).code()).isEqualTo("ELEVE_INTROUVABLE");
    assertThat(get(DIRECTEUR_B, B, "/api/v1/eleves/" + UUID.randomUUID() + "/assiduite").code())
        .isEqualTo("ELEVE_INTROUVABLE");
  }

  @Test
  void unRoleDansUneAutreEcoleNeSertPasIci() throws Exception {
    Fixtures.appartenance(superUtilisateur(), B, ENSEIGNANT, "DIRECTEUR");
    assertThat(get(ENSEIGNANT, A, url(awa)).code()).isEqualTo("ACCES_REFUSE");
  }

  @Test
  void unElevePresentDansSaNouvelleClasseNEstPasAbsentLaDemiJournee() throws Exception {
    publie(sixiemeB, 0, JOUR, List.of(cours("WEDNESDAY", m10, maths)));
    Reponse change =
        put(
            DIRECTEUR_A,
            A,
            "/api/v1/inscriptions/" + awa,
            0,
            corps("classeId", sixiemeB, "redoublant", false, "optionIds", List.of()));
    assertThat(change.statut()).as(change.corps().toString()).isEqualTo(200);
    JsonNode nouvelle = seance(JOUR, sixiemeB, "10:00");
    Reponse appel = faire(ENSEIGNANT, nouvelle, saisie(List.of(present(awa))));
    assertThat(appel.statut()).as(appel.corps().toString()).isEqualTo(200);
    JsonNode deAwa = assiduite(awa);
    assertThat(deAwa.path("absences").asInt()).isEqualTo(2);
    assertThat(deAwa.path("demiJourneesAbsence").asInt()).isZero();
  }
}
