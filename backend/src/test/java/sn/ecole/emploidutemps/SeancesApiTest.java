package sn.ecole.emploidutemps;

import static org.assertj.core.api.Assertions.assertThat;
import static sn.ecole.Fixtures.CENSEUR_A;
import static sn.ecole.Fixtures.COMPTABLE_A;
import static sn.ecole.Fixtures.DIRECTEUR_A;
import static sn.ecole.Fixtures.DIRECTEUR_B;
import static sn.ecole.Fixtures.SECRETARIAT_A;
import static sn.ecole.Fixtures.SURVEILLANT_A;

import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import tools.jackson.databind.JsonNode;

/**
 * Séances générées une fois par journée, annulations, jour non travaillé, remplaçant, réglage de
 * l'appel, droits et isolement.
 */
class SeancesApiTest extends TestEmploiDuTemps {

  @Test
  void lesSeancesDuJourSuiventLaSemaineTypeEtLesDemiJournees() throws Exception {
    emploiDuTempsDeLaSixiemeA();
    List<JsonNode> sixieme = seancesDe(DIRECTEUR_A, JOUR, sixiemeA);
    assertThat(sixieme)
        .extracting(s -> s.path("matiere").asText())
        .containsExactly("Mathématiques", "Sciences de la vie et de la Terre");
    assertThat(sixieme.getFirst().path("enseignantId").asText()).isEqualTo(ENSEIGNANT.toString());
    assertThat(sixieme.getFirst().path("salle").asText()).isEqualTo("Salle 1");
    // CI A (demi-journée) : le mercredi, le matin seulement (8 h – 12 h 30), avec son titulaire.
    List<JsonNode> ci = seancesDe(DIRECTEUR_A, JOUR, ciA);
    assertThat(ci)
        .singleElement()
        .satisfies(
            s -> {
              assertThat(s.path("demiJournee").asText()).isEqualTo("MATIN");
              assertThat(s.path("debut").asText()).startsWith("08:00");
              assertThat(s.path("fin").asText()).startsWith("12:30");
              assertThat(s.path("enseignantId").asText()).isEqualTo(MAITRE.toString());
            });
    // Sans semaine type, la 6e B n'a pas de séance.
    assertThat(seancesDe(DIRECTEUR_A, JOUR, sixiemeB)).isEmpty();
    // Une seconde lecture ne génère rien de plus.
    seances(DIRECTEUR_A, JOUR);
    assertThat(compterSeancesEnBase(JOUR)).isEqualTo(3);
  }

  @Test
  void deuxGenerationsSimultaneesDonnentUneSeuleSerieDeSeances() throws Exception {
    emploiDuTempsDeLaSixiemeA();
    ExecutorService pool = Executors.newFixedThreadPool(4);
    CountDownLatch depart = new CountDownLatch(1);
    try {
      List<Future<Integer>> lectures = new ArrayList<>();
      for (int i = 0; i < 4; i++) {
        Callable<Integer> lecture =
            () -> {
              depart.await();
              return get(CENSEUR_A, A, "/api/v1/seances?date=" + DEMAIN).statut();
            };
        lectures.add(pool.submit(lecture));
      }
      depart.countDown();
      for (Future<Integer> f : lectures) {
        assertThat(f.get()).isEqualTo(200);
      }
    } finally {
      pool.shutdownNow();
    }
    // Jeudi : maths à 8 h et 15 h en 6e A, matin et après-midi au CI A.
    assertThat(compterSeancesEnBase(DEMAIN)).isEqualTo(4);
    assertThat(
            superUtilisateur()
                .queryForObject(
                    "SELECT count(*) FROM ecole.journee_seances WHERE date = ?",
                    Integer.class,
                    DEMAIN))
        .isEqualTo(1);
  }

  @Test
  void aucunSeanceUnJourFerieHorsAnneeOuAbsentDeLaGrille() throws Exception {
    emploiDuTempsDeLaSixiemeA();
    LocalDate vendredi = JOUR.plusDays(2);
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
                vendredi.toString(),
                "dateFin",
                vendredi.toString()));
    assertThat(ferie.statut()).as(ferie.corps().toString()).isEqualTo(201);
    assertThat(seances(DIRECTEUR_A, vendredi)).isEmpty();
    assertThat(seances(DIRECTEUR_A, JOUR.plusDays(4))).as("dimanche").isEmpty();
    assertThat(seances(DIRECTEUR_A, LocalDate.of(2027, 8, 2))).as("hors année").isEmpty();
  }

  @Test
  void unFerieAjouteApresLaGenerationRetireLesSeancesDuJour() throws Exception {
    emploiDuTempsDeLaSixiemeA();
    assertThat(seances(DIRECTEUR_A, DEMAIN)).hasSize(4);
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
                DEMAIN.toString(),
                "dateFin",
                DEMAIN.toString()));
    assertThat(ferie.statut()).isEqualTo(201);
    assertThat(seances(DIRECTEUR_A, DEMAIN)).isEmpty();

    // Le férié retiré : les séances reviennent.
    assertThat(
            delete(
                    DIRECTEUR_A,
                    A,
                    "/api/v1/annees-scolaires/" + annee + "/calendrier/" + ferie.id())
                .statut())
        .isEqualTo(204);
    assertThat(seances(DIRECTEUR_A, DEMAIN)).hasSize(4);
  }

  @Test
  void lHorlogeAvanceeGenereLeJourSuivant() throws Exception {
    emploiDuTempsDeLaSixiemeA();
    horloge.avancer(Duration.ofDays(1));
    Reponse r = get(DIRECTEUR_A, A, "/api/v1/seances");
    assertThat(r.corps()).hasSize(4);
    assertThat(r.corps().get(0).path("date").asText()).isEqualTo(DEMAIN.toString());
  }

  @Test
  void laDirectionAnnuleAvecMotifPuisRetablitAvantLeDebut() throws Exception {
    emploiDuTempsDeLaSixiemeA();
    JsonNode s = seance(DEMAIN, sixiemeA, "08:00");
    assertThat(annuler(DIRECTEUR_A, s, corps()).code()).isEqualTo("MOTIF_REQUIS");
    Reponse annulee = annuler(CENSEUR_A, s, corps("motif", "Sortie pédagogique"));
    assertThat(annulee.statut()).as(annulee.corps().toString()).isEqualTo(200);
    assertThat(annulee.corps().path("statut").asText()).isEqualTo("ANNULEE");
    assertThat(annulee.corps().path("cause").asText()).isEqualTo("AUTRE");
    assertThat(annuler(CENSEUR_A, annulee.corps(), corps("motif", "Encore")).code())
        .isEqualTo("SEANCE_DEJA_ANNULEE");

    Reponse retablie =
        envoyer(
            HttpMethod.DELETE,
            DIRECTEUR_A,
            "/api/v1/seances/" + s.path("id").asText() + "/annulation",
            annulee.corps(),
            null);
    assertThat(retablie.statut()).as(retablie.corps().toString()).isEqualTo(200);
    assertThat(retablie.corps().path("statut").asText()).isEqualTo("PREVUE");

    // Une séance commencée (10 h, il est 10 h) ne se rétablit plus.
    JsonNode commencee = seance(JOUR, sixiemeA, "10:00");
    JsonNode annuleeDuJour = annuler(DIRECTEUR_A, commencee, corps("motif", "Panne")).corps();
    assertThat(
            envoyer(
                    HttpMethod.DELETE,
                    DIRECTEUR_A,
                    "/api/v1/seances/" + commencee.path("id").asText() + "/annulation",
                    annuleeDuJour,
                    null)
                .code())
        .isEqualTo("SEANCE_COMMENCEE");
    assertThat(
            superUtilisateur()
                .queryForObject(
                    "SELECT count(*) FROM ecole.journal_audit WHERE action IN"
                        + " ('SEANCE_ANNULEE', 'SEANCE_RETABLIE') AND id_cible IN (?, ?)",
                    Integer.class,
                    UUID.fromString(s.path("id").asText()),
                    UUID.fromString(commencee.path("id").asText())))
        .isEqualTo(3);
  }

  @Test
  void leSurveillantAnnuleUneSeanceDuJourDeSesCyclesPourAbsenceDeLEnseignant() throws Exception {
    emploiDuTempsDeLaSixiemeA();
    JsonNode s = seance(JOUR, sixiemeA, "10:00");
    // L'annulation générale (cause, motif, jour à venir) reste à la direction et au censeur.
    assertThat(annuler(SURVEILLANT_A, s, corps("motif", "x")).code()).isEqualTo("ACCES_REFUSE");
    Reponse r = absence(s);
    assertThat(r.statut()).as(r.corps().toString()).isEqualTo(200);
    assertThat(r.corps().path("cause").asText()).isEqualTo("ABSENCE_ENSEIGNANT");
    assertThat(r.corps().path("motif").asText()).isEqualTo("Absence de l'enseignant");
    assertThat(absence(r.corps()).code()).isEqualTo("SEANCE_DEJA_ANNULEE");

    assertThat(absence(seance(DEMAIN, sixiemeA, "08:00")).code()).isEqualTo("SEANCE_HORS_JOUR");
    // Le CI A n'est pas de ses cycles : même refus qu'une séance inconnue.
    JsonNode ci = seancesDe(DIRECTEUR_A, JOUR, ciA).getFirst();
    Reponse horsCycle = absence(ci);
    Reponse inconnue =
        envoyer(
            HttpMethod.POST,
            SURVEILLANT_A,
            "/api/v1/seances/" + UUID.randomUUID() + "/absence-enseignant",
            ci,
            null);
    assertThat(horsCycle.code()).isEqualTo("HORS_PERIMETRE");
    assertThat(inconnue.statut() + inconnue.code() + inconnue.corps().path("detail"))
        .isEqualTo(horsCycle.statut() + horsCycle.code() + horsCycle.corps().path("detail"));
    // Il ne voit que les séances de ses cycles, par son propre accès.
    Reponse miennes = get(SURVEILLANT_A, A, "/api/v1/surveillance/seances");
    assertThat(miennes.corps()).hasSize(2);
    assertThat(miennes.corps())
        .allSatisfy(x -> assertThat(x.path("classeId").asText()).isEqualTo(sixiemeA.toString()));
    assertThat(get(SURVEILLANT_A, A, "/api/v1/seances").code()).isEqualTo("ACCES_REFUSE");
    assertThat(get(DIRECTEUR_A, A, "/api/v1/surveillance/seances").code())
        .isEqualTo("ACCES_REFUSE");
  }

  @Test
  void uneSeanceTermineeNeSAnnulePlus() throws Exception {
    emploiDuTempsDeLaSixiemeA();
    horloge.avancer(Duration.ofHours(1)); // 11 h : la séance de 8 h est terminée.
    JsonNode terminee = seance(JOUR, sixiemeA, "08:00");
    assertThat(annuler(DIRECTEUR_A, terminee, corps("motif", "Trop tard")).code())
        .isEqualTo("SEANCE_TERMINEE");
    assertThat(absence(terminee).code()).isEqualTo("SEANCE_TERMINEE");
    assertThat(seance(JOUR, sixiemeA, "08:00").path("statut").asText()).isEqualTo("PREVUE");
  }

  @Test
  void leSurveillantNAgitQueSurSesCyclesMemeAvecUnAutreRole() throws Exception {
    emploiDuTempsDeLaSixiemeA();
    // Surveillant (cycle moyen) et aussi secrétariat, qui voit toute l'école : ses actions de
    // surveillant restent limitées à ses cycles.
    sn.ecole.Fixtures.appartenance(superUtilisateur(), A, SURVEILLANT_A, "SECRETARIAT");
    assertThat(get(SURVEILLANT_A, A, "/api/v1/surveillance/seances").corps())
        .allSatisfy(x -> assertThat(x.path("classeId").asText()).isEqualTo(sixiemeA.toString()));
    JsonNode ci = seancesDe(DIRECTEUR_A, JOUR, ciA).getFirst();
    assertThat(absence(ci).code()).isEqualTo("HORS_PERIMETRE");
    assertThat(seancesDe(DIRECTEUR_A, JOUR, ciA).getFirst().path("statut").asText())
        .isEqualTo("PREVUE");
  }

  @Test
  void leSurveillantNeVoitQueLesSeancesDAujourdhuiDeSesCyclesEnVigueur() throws Exception {
    emploiDuTempsDeLaSixiemeA();
    // Toujours aujourd'hui, quelle que soit la date demandée.
    assertThat(get(SURVEILLANT_A, A, "/api/v1/surveillance/seances?date=" + DEMAIN).corps())
        .hasSize(2)
        .allSatisfy(x -> assertThat(x.path("date").asText()).isEqualTo(JOUR.toString()));
    // Surveillance du moyen qui finit ce soir (fin exclue : demain), ou qui commence demain.
    UUID partant = UUID.fromString("01930000-0000-7000-8000-0000000001e4");
    UUID arrivant = UUID.fromString("01930000-0000-7000-8000-0000000001e5");
    surveiller(partant, List.of("MOYEN"), RENTREE, DEMAIN);
    surveiller(arrivant, List.of("MOYEN"), DEMAIN, null);
    assertThat(get(partant, A, "/api/v1/surveillance/seances").corps()).hasSize(2);
    assertThat(get(arrivant, A, "/api/v1/surveillance/seances").corps()).isEmpty();
    JsonNode svt = seance(JOUR, sixiemeA, "10:00");
    assertThat(absence(arrivant, svt).code()).isEqualTo("HORS_PERIMETRE");

    horloge.avancer(Duration.ofDays(1));
    assertThat(get(partant, A, "/api/v1/surveillance/seances").corps()).isEmpty();
    assertThat(absence(partant, seance(DEMAIN, sixiemeA, "15:00")).code())
        .isEqualTo("HORS_PERIMETRE");
    assertThat(get(arrivant, A, "/api/v1/surveillance/seances").corps())
        .hasSize(2)
        .allSatisfy(x -> assertThat(x.path("date").asText()).isEqualTo(DEMAIN.toString()));
  }

  @Test
  void lAnnulationEnMasseLaisseLesSeancesTermineesSeulLeJourNonTravailleLesAnnule()
      throws Exception {
    emploiDuTempsDeLaSixiemeA();
    horloge.avancer(Duration.ofHours(1)); // 11 h : la séance de 8 h est terminée.
    Reponse greve =
        post(
            DIRECTEUR_A,
            A,
            "/api/v1/seances/annulations",
            corps("date", JOUR.toString(), "portee", "ECOLE", "motif", "Grève"));
    assertThat(greve.statut()).as(greve.corps().toString()).isEqualTo(200);
    // SVT à 10 h et la matinée du CI A ; pas les maths de 8 h.
    assertThat(greve.corps().path("seances").asInt()).isEqualTo(2);
    assertThat(seance(JOUR, sixiemeA, "08:00").path("statut").asText()).isEqualTo("PREVUE");

    Reponse chome =
        post(
            DIRECTEUR_A,
            A,
            "/api/v1/jours-non-travailles",
            corps("date", JOUR.toString(), "motif", "Tamkharit (décret)"));
    assertThat(chome.corps().path("seances").asInt()).isEqualTo(3);
    assertThat(seance(JOUR, sixiemeA, "08:00").path("cause").asText())
        .isEqualTo("JOUR_NON_TRAVAILLE");
  }

  @Test
  void lAnnulationEnMasseVersUneClasseOuUnEnseignantInconnusEstRefusee() throws Exception {
    emploiDuTempsDeLaSixiemeA();
    Reponse classe =
        post(
            DIRECTEUR_A,
            A,
            "/api/v1/seances/annulations",
            corps(
                "date",
                DEMAIN.toString(),
                "portee",
                "CLASSE",
                "classeId",
                UUID.randomUUID(),
                "motif",
                "Sortie"));
    assertThat(classe.statut()).isEqualTo(404);
    assertThat(classe.code()).isEqualTo("CLASSE_INTROUVABLE");
    // Une personne de l'école sans le rôle enseignant n'est pas une cible.
    Reponse enseignant =
        post(
            DIRECTEUR_A,
            A,
            "/api/v1/seances/annulations",
            corps(
                "date",
                DEMAIN.toString(),
                "portee",
                "ENSEIGNANT",
                "enseignantId",
                SECRETARIAT_A,
                "motif",
                "Grève"));
    assertThat(enseignant.statut()).isEqualTo(404);
    assertThat(enseignant.code()).isEqualTo("ENSEIGNANT_INTROUVABLE");
    assertThat(seances(DIRECTEUR_A, DEMAIN))
        .allSatisfy(s -> assertThat(s.path("statut").asText()).isEqualTo("PREVUE"));
  }

  @Test
  void avecUnRemplacantLaSeanceALieuEtSonRemplacantNeSeRetirePlusUneFoisTerminee()
      throws Exception {
    emploiDuTempsDeLaSixiemeA();
    UUID libre = UUID.fromString("01930000-0000-7000-8000-0000000001e6");
    sn.ecole.Fixtures.appartenance(superUtilisateur(), A, libre, "ENSEIGNANT");
    publie(sixiemeB, 0, JOUR, List.of(cours("WEDNESDAY", m10, maths)));
    JsonNode s = seance(JOUR, sixiemeB, "10:00");
    String url = "/api/v1/seances/" + s.path("id").asText() + "/remplacant";
    Reponse designe = envoyer(HttpMethod.PUT, DIRECTEUR_A, url, s, corps("remplacantId", libre));
    assertThat(designe.statut()).as(designe.corps().toString()).isEqualTo(200);
    assertThat(designe.brut().getHeader("Cache-Control")).contains("no-store");

    // Le remplaçant voit sa séance, sans savoir qui il remplace.
    assertThat(get(libre, A, "/api/v1/moi/seances").corps())
        .singleElement()
        .satisfies(
            x -> {
              assertThat(x.path("enseignantId").asText()).isEqualTo(libre.toString());
              assertThat(x.path("enseignantPrevuId").isNull()).isTrue();
            });
    // La séance a lieu : l'absence de l'enseignant prévu ne l'annule pas.
    assertThat(absence(designe.corps()).code()).isEqualTo("SEANCE_REMPLACEE");
    assertThat(
            annuler(
                    DIRECTEUR_A,
                    designe.corps(),
                    corps("cause", "ABSENCE_ENSEIGNANT", "motif", "Absent"))
                .code())
        .isEqualTo("SEANCE_REMPLACEE");

    horloge.avancer(Duration.ofHours(3)); // 13 h : la séance (10 h – 12 h) est terminée.
    JsonNode terminee = seance(JOUR, sixiemeB, "10:00");
    assertThat(envoyer(HttpMethod.DELETE, DIRECTEUR_A, url, terminee, null).code())
        .isEqualTo("SEANCE_TERMINEE");
    assertThat(seance(JOUR, sixiemeB, "10:00").path("remplacantId").asText())
        .isEqualTo(libre.toString());
  }

  @Test
  void lEnseignantNeGenereQueLaJourneeDAujourdhui() throws Exception {
    emploiDuTempsDeLaSixiemeA();
    assertThat(get(ENSEIGNANT, A, "/api/v1/moi/seances?date=" + DEMAIN).corps()).isEmpty();
    assertThat(journeeGeneree(DEMAIN)).isZero();
    assertThat(get(ENSEIGNANT, A, "/api/v1/moi/seances").corps()).hasSize(1);
    assertThat(journeeGeneree(JOUR)).isEqualTo(1);
    // Générée à l'avance par la direction, la journée lui est visible.
    seances(DIRECTEUR_A, DEMAIN);
    assertThat(get(ENSEIGNANT, A, "/api/v1/moi/seances?date=" + DEMAIN).corps()).hasSize(2);
  }

  private int journeeGeneree(LocalDate date) {
    return superUtilisateur()
        .queryForObject(
            "SELECT count(*) FROM ecole.journee_seances WHERE tenant_id = ? AND date = ?",
            Integer.class,
            A,
            date);
  }

  @Test
  void unJourPasseAuDelaDeLaFenetreNEstPasGenere() throws Exception {
    emploiDuTempsDeLaSixiemeA();
    LocalDate ancien = JOUR.minusDays(9); // lundi 26 octobre, jour de classe de l'année
    assertThat(seances(DIRECTEUR_A, ancien)).isEmpty();
    assertThat(
            superUtilisateur()
                .queryForObject(
                    "SELECT count(*) FROM ecole.journee_seances WHERE date = ?",
                    Integer.class,
                    ancien))
        .isZero();
    // Dans la fenêtre de rattrapage (7 jours), la journée se génère.
    assertThat(seances(DIRECTEUR_A, JOUR.minusDays(2))).isNotEmpty();
  }

  private Reponse absence(JsonNode seance) throws Exception {
    return absence(SURVEILLANT_A, seance);
  }

  private Reponse absence(UUID surveillant, JsonNode seance) throws Exception {
    return envoyer(
        HttpMethod.POST,
        surveillant,
        "/api/v1/seances/" + seance.path("id").asText() + "/absence-enseignant",
        seance,
        null);
  }

  @Test
  void lEnseignantVoitSesSeancesAnnuleesSansMotifNiCause() throws Exception {
    emploiDuTempsDeLaSixiemeA();
    // Demain (une séance terminée ne s'annule plus), journée générée par la direction.
    annuler(DIRECTEUR_A, seance(DEMAIN, sixiemeA, "08:00"), corps("motif", "Raison privée"));
    JsonNode miennes = get(ENSEIGNANT, A, "/api/v1/moi/seances?date=" + DEMAIN).corps();
    assertThat(miennes)
        .filteredOn(s -> s.path("debut").asText().startsWith("08:00"))
        .singleElement()
        .satisfies(
            s -> {
              assertThat(s.path("statut").asText()).isEqualTo("ANNULEE");
              assertThat(s.path("motif").isNull()).isTrue();
              assertThat(s.path("cause").isNull()).isTrue();
            });
    assertThat(get(ENSEIGNANT, A, "/api/v1/seances").code()).isEqualTo("ACCES_REFUSE");
    assertThat(get(SECRETARIAT_A, A, "/api/v1/seances").code()).isEqualTo("ACCES_REFUSE");
    assertThat(get(COMPTABLE_A, A, "/api/v1/seances").code()).isEqualTo("ACCES_REFUSE");
  }

  @Test
  void leRemplacantFaitCetteSeanceSeulementEtDoitEtreLibreEtEnseignant() throws Exception {
    emploiDuTempsDeLaSixiemeA();
    publie(sixiemeB, 0, JOUR, List.of(cours("THURSDAY", m10, maths)));
    JsonNode maths6B = seance(DEMAIN, sixiemeB, "10:00");
    String url = "/api/v1/seances/" + maths6B.path("id").asText() + "/remplacant";

    assertThat(
            envoyer(HttpMethod.PUT, DIRECTEUR_A, url, maths6B, corps("remplacantId", SECRETARIAT_A))
                .code())
        .isEqualTo("ROLE_REQUIS");
    assertThat(
            envoyer(HttpMethod.PUT, SURVEILLANT_A, url, maths6B, corps("remplacantId", COLLEGUE))
                .code())
        .isEqualTo("ACCES_REFUSE");
    Reponse r = envoyer(HttpMethod.PUT, CENSEUR_A, url, maths6B, corps("remplacantId", COLLEGUE));
    assertThat(r.statut()).as(r.corps().toString()).isEqualTo(200);
    assertThat(r.corps().path("enseignantId").asText()).isEqualTo(COLLEGUE.toString());
    assertThat(r.corps().path("enseignantPrevuId").asText()).isEqualTo(ENSEIGNANT.toString());

    // Le remplaçant la voit dans ses séances ; l'enseignant prévu ne l'a plus.
    assertThat(get(COLLEGUE, A, "/api/v1/moi/seances?date=" + DEMAIN).corps())
        .extracting(s -> s.path("id").asText())
        .contains(maths6B.path("id").asText());
    assertThat(get(ENSEIGNANT, A, "/api/v1/moi/seances?date=" + DEMAIN).corps())
        .extracting(s -> s.path("id").asText())
        .doesNotContain(maths6B.path("id").asText());
    // Son périmètre ne s'élargit pas : la 6e B reste hors de ses classes.
    assertThat(get(COLLEGUE, A, "/api/v1/classes/" + sixiemeB).code()).isEqualTo("HORS_PERIMETRE");

    // L'enseignant de maths a cours à 8 h en 6e A : il ne peut pas remplacer à 8 h ailleurs.
    publie(sixiemeB, 1, DEMAIN.plusDays(1), List.of(cours("FRIDAY", m8, svt)));
    JsonNode svt6B = seance(DEMAIN.plusDays(1), sixiemeB, "08:00");
    publieMathsLeVendredi();
    assertThat(
            envoyer(
                    HttpMethod.PUT,
                    DIRECTEUR_A,
                    "/api/v1/seances/" + svt6B.path("id").asText() + "/remplacant",
                    svt6B,
                    corps("remplacantId", ENSEIGNANT))
                .code())
        .isEqualTo("REMPLACANT_OCCUPE");
  }

  /** Maths en 6e A le vendredi à 8 h (nouvelle version à partir de vendredi). */
  private void publieMathsLeVendredi() throws Exception {
    publie(sixiemeA, 1, DEMAIN.plusDays(1), List.of(cours("FRIDAY", m8, maths)));
  }

  @Test
  void uneSeanceNeSeRetablitPasSiSonRemplacantEstPrisAilleurs() throws Exception {
    JsonNode maths6B = mathsEn6BEtEspagnolEn6AAuMemeMoment();
    JsonNode remplacee = remplacer(maths6B, COLLEGUE).corps();
    JsonNode annulee = annuler(DIRECTEUR_A, remplacee, corps("motif", "Sortie")).corps();
    // La séance annulée le libère : il remplace ailleurs à la même heure.
    Reponse ailleurs = remplacer(seance(DEMAIN, sixiemeA, "10:00"), COLLEGUE);
    assertThat(ailleurs.statut()).as(ailleurs.corps().toString()).isEqualTo(200);

    Reponse refus = retablir(annulee);
    assertThat(refus.statut()).isEqualTo(409);
    assertThat(refus.code()).isEqualTo("REMPLACANT_OCCUPE");
    assertThat(seance(DEMAIN, sixiemeB, "10:00").path("statut").asText()).isEqualTo("ANNULEE");

    // Libéré de l'autre séance, il reprend celle-ci.
    Reponse retrait =
        envoyer(
            HttpMethod.DELETE,
            DIRECTEUR_A,
            urlRemplacant(ailleurs.corps()),
            ailleurs.corps(),
            null);
    assertThat(retrait.statut()).as(retrait.corps().toString()).isEqualTo(200);
    Reponse retablie = retablir(annulee);
    assertThat(retablie.statut()).as(retablie.corps().toString()).isEqualTo(200);
    assertThat(retablie.corps().path("enseignantId").asText()).isEqualTo(COLLEGUE.toString());
  }

  @Test
  void uneSeanceNeSeRetablitPasSiSonEnseignantRemplaceAilleurs() throws Exception {
    JsonNode maths6B = mathsEn6BEtEspagnolEn6AAuMemeMoment();
    JsonNode annulee = annuler(DIRECTEUR_A, maths6B, corps("motif", "Sortie")).corps();
    Reponse ailleurs = remplacer(seance(DEMAIN, sixiemeA, "10:00"), ENSEIGNANT);
    assertThat(ailleurs.statut()).as(ailleurs.corps().toString()).isEqualTo(200);

    assertThat(retablir(annulee).code()).isEqualTo("REMPLACANT_OCCUPE");
  }

  @Test
  void leRemplacantNeSeRetirePasSiLEnseignantPrevuRemplaceAilleurs() throws Exception {
    JsonNode maths6B = mathsEn6BEtEspagnolEn6AAuMemeMoment();
    JsonNode remplacee = remplacer(maths6B, COLLEGUE).corps();
    Reponse ailleurs = remplacer(seance(DEMAIN, sixiemeA, "10:00"), ENSEIGNANT);
    assertThat(ailleurs.statut()).as(ailleurs.corps().toString()).isEqualTo(200);

    Reponse refus =
        envoyer(HttpMethod.DELETE, DIRECTEUR_A, urlRemplacant(remplacee), remplacee, null);
    assertThat(refus.code()).isEqualTo("REMPLACANT_OCCUPE");
    assertThat(seance(DEMAIN, sixiemeB, "10:00").path("enseignantId").asText())
        .isEqualTo(COLLEGUE.toString());
  }

  @Test
  void unConflitEntreSesSeulesAffectationsNEmpechePasDeRetablir() throws Exception {
    JsonNode maths6B = mathsEn6BEtEspagnolEn6AAuMemeMoment();
    // Affectation créée après la publication : conflit signalé, jamais bloquant.
    Reponse affectation =
        post(
            DIRECTEUR_A,
            A,
            "/api/v1/affectations",
            corps(
                "type",
                "ENSEIGNEMENT",
                "anneeId",
                annee,
                "utilisateurId",
                ENSEIGNANT,
                "classeId",
                sixiemeA,
                "matiereId",
                esp,
                "debut",
                RENTREE.toString()));
    assertThat(affectation.statut()).as(affectation.corps().toString()).isEqualTo(201);
    JsonNode annulee = annuler(DIRECTEUR_A, maths6B, corps("motif", "Sortie")).corps();

    Reponse retablie = retablir(annulee);
    assertThat(retablie.statut()).as(retablie.corps().toString()).isEqualTo(200);
  }

  /** Jeudi à 10 h : maths en 6e B (séance renvoyée), espagnol sans enseignant affecté en 6e A. */
  private JsonNode mathsEn6BEtEspagnolEn6AAuMemeMoment() throws Exception {
    publie(sixiemeA, 0, JOUR, List.of(cours("THURSDAY", m10, esp)));
    publie(sixiemeB, 0, JOUR, List.of(cours("THURSDAY", m10, maths)));
    return seance(DEMAIN, sixiemeB, "10:00");
  }

  private static String urlRemplacant(JsonNode seance) {
    return "/api/v1/seances/" + seance.path("id").asText() + "/remplacant";
  }

  private Reponse remplacer(JsonNode seance, UUID qui) throws Exception {
    return envoyer(
        HttpMethod.PUT, DIRECTEUR_A, urlRemplacant(seance), seance, corps("remplacantId", qui));
  }

  private Reponse retablir(JsonNode seance) throws Exception {
    return envoyer(
        HttpMethod.DELETE,
        DIRECTEUR_A,
        "/api/v1/seances/" + seance.path("id").asText() + "/annulation",
        seance,
        null);
  }

  @Test
  void laNouvelleVersionReconcilieLesJourneesFuturesDejaGenerees() throws Exception {
    emploiDuTempsDeLaSixiemeA();
    // Jeudi généré à l'avance : maths à 8 h annulée, maths à 15 h.
    annuler(DIRECTEUR_A, seance(DEMAIN, sixiemeA, "08:00"), corps("motif", "Conseil de classe"));
    // Nouvelle version dès jeudi : maths à 8 h (inchangé) et SVT à 10 h ; plus de maths à 15 h.
    publie(sixiemeA, 1, DEMAIN, List.of(cours("THURSDAY", m8, maths), cours("THURSDAY", m10, svt)));

    List<JsonNode> jeudi = seancesDe(DIRECTEUR_A, DEMAIN, sixiemeA);
    assertThat(jeudi)
        .extracting(s -> s.path("debut").asText().substring(0, 5))
        .containsExactly("08:00", "10:00");
    assertThat(jeudi.getFirst().path("statut").asText())
        .as("annulation conservée")
        .isEqualTo("ANNULEE");
    // Le passé et le jour même ne changent pas.
    assertThat(seancesDe(DIRECTEUR_A, JOUR, sixiemeA)).hasSize(2);
  }

  @Test
  void annulationEnMasseParEnseignantCycleOuClasse() throws Exception {
    emploiDuTempsDeLaSixiemeA();
    Reponse r =
        post(
            CENSEUR_A,
            A,
            "/api/v1/seances/annulations",
            corps(
                "date",
                DEMAIN.toString(),
                "portee",
                "ENSEIGNANT",
                "enseignantId",
                ENSEIGNANT,
                "motif",
                "Grève"));
    assertThat(r.statut()).as(r.corps().toString()).isEqualTo(200);
    assertThat(r.corps().path("seances").asInt()).isEqualTo(2);
    Reponse cycle =
        post(
            DIRECTEUR_A,
            A,
            "/api/v1/seances/annulations",
            corps(
                "date",
                DEMAIN.toString(),
                "portee",
                "CYCLE",
                "cycle",
                "ELEMENTAIRE",
                "motif",
                "Sortie"));
    assertThat(cycle.corps().path("seances").asInt()).isEqualTo(2);
    assertThat(seances(DIRECTEUR_A, DEMAIN))
        .allSatisfy(s -> assertThat(s.path("cause").asText()).isEqualTo("ANNULATION_GROUPEE"));
    assertThat(
            post(
                    SURVEILLANT_A,
                    A,
                    "/api/v1/seances/annulations",
                    corps("date", DEMAIN.toString(), "portee", "ECOLE", "motif", "x"))
                .code())
        .isEqualTo("ACCES_REFUSE");
    assertThat(
            post(
                    DIRECTEUR_A,
                    A,
                    "/api/v1/seances/annulations",
                    corps("date", JOUR.minusDays(1).toString(), "portee", "ECOLE", "motif", "x"))
                .code())
        .isEqualTo("JOURNEE_PASSEE");
  }

  @Test
  void unJourNonTravailleAnnuleToutLeJourMemeEtBloqueLaGeneration() throws Exception {
    emploiDuTempsDeLaSixiemeA();
    seances(DIRECTEUR_A, JOUR);
    Reponse r =
        post(
            DIRECTEUR_A,
            A,
            "/api/v1/jours-non-travailles",
            corps("date", JOUR.toString(), "motif", "Tamkharit (décret)"));
    assertThat(r.statut()).as(r.corps().toString()).isEqualTo(201);
    assertThat(r.corps().path("seances").asInt()).isEqualTo(3);
    assertThat(seances(DIRECTEUR_A, JOUR))
        .allSatisfy(
            s -> {
              assertThat(s.path("statut").asText()).isEqualTo("ANNULEE");
              assertThat(s.path("cause").asText()).isEqualTo("JOUR_NON_TRAVAILLE");
            });
    assertThat(
            post(
                    DIRECTEUR_A,
                    A,
                    "/api/v1/jours-non-travailles",
                    corps("date", JOUR.toString(), "motif", "x"))
                .code())
        .isEqualTo("JOUR_DEJA_DECLARE");
    JsonNode s = seance(JOUR, sixiemeA, "10:00");
    assertThat(
            envoyer(
                    HttpMethod.DELETE,
                    DIRECTEUR_A,
                    "/api/v1/seances/" + s.path("id").asText() + "/annulation",
                    s,
                    null)
                .code())
        .isIn("SEANCE_JOUR_NON_TRAVAILLE", "SEANCE_COMMENCEE");
    // Un jour déclaré à l'avance n'aura aucune séance prévue.
    post(
        DIRECTEUR_A,
        A,
        "/api/v1/jours-non-travailles",
        corps("date", DEMAIN.toString(), "motif", "Korité"));
    assertThat(seances(DIRECTEUR_A, DEMAIN))
        .allSatisfy(x -> assertThat(x.path("statut").asText()).isEqualTo("ANNULEE"));
    assertThat(get(DIRECTEUR_A, A, "/api/v1/jours-non-travailles").corps()).hasSize(2);
    assertThat(
            post(
                    SURVEILLANT_A,
                    A,
                    "/api/v1/jours-non-travailles",
                    corps("date", DEMAIN.plusDays(1).toString(), "motif", "x"))
                .code())
        .isEqualTo("ACCES_REFUSE");
  }

  @Test
  void uneAutreEcoleNeVoitNiNeModifieLesSeances() throws Exception {
    emploiDuTempsDeLaSixiemeA();
    JsonNode s = seance(JOUR, sixiemeA, "10:00");
    creerEtOuvrirAnnee(DIRECTEUR_B, B);
    assertThat(get(DIRECTEUR_B, B, "/api/v1/seances?date=" + JOUR).corps()).isEmpty();
    var requete =
        org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(
                "/api/v1/seances/" + s.path("id").asText() + "/annulation")
            .header("If-Match", "\"" + s.path("version").asInt() + "\"")
            .contentType("application/json")
            .content(JSON.writeValueAsString(corps("motif", "Intrusion")));
    assertThat(executer(requete, DIRECTEUR_B, B).code()).isEqualTo("SEANCE_INTROUVABLE");
    assertThat(seance(JOUR, sixiemeA, "10:00").path("statut").asText()).isEqualTo("PREVUE");
  }

  @Test
  void leModeDAppelEtLHeureDeSeparationSeReglentParLaDirection() throws Exception {
    JsonNode cycle = null;
    for (JsonNode c : get(DIRECTEUR_A, A, "/api/v1/cycles").corps()) {
      if ("ELEMENTAIRE".equals(c.path("code").asText())) {
        cycle = c;
      }
    }
    assertThat(cycle.path("modeAppel").asText()).isEqualTo("DEMI_JOURNEE");
    assertThat(cycle.path("separationDemiJournee").asText()).startsWith("13:00");
    String url = "/api/v1/cycles/" + elementaire + "/appel";
    int version = cycle.path("version").asInt();
    assertThat(put(CENSEUR_A, A, url, version, corps("modeAppel", "DEMI_JOURNEE")).code())
        .isEqualTo("ACCES_REFUSE");
    assertThat(
            put(
                    DIRECTEUR_A,
                    A,
                    url,
                    version,
                    corps("modeAppel", "DEMI_JOURNEE", "separationDemiJournee", "09:00"))
                .code())
        .isEqualTo("SEPARATION_INVALIDE");
    Reponse r =
        put(
            DIRECTEUR_A,
            A,
            url,
            version,
            corps("modeAppel", "DEMI_JOURNEE", "separationDemiJournee", "10:15"));
    assertThat(r.statut()).as(r.corps().toString()).isEqualTo(200);
    // Mercredi : 8 h – 10 h le matin, 10 h 30 – 12 h 30 l'après-midi.
    assertThat(seancesDe(DIRECTEUR_A, JOUR, ciA))
        .extracting(
            s -> s.path("demiJournee").asText() + " " + s.path("debut").asText().substring(0, 5))
        .containsExactly("MATIN 08:00", "APRES_MIDI 10:30");
    assertThat(
            superUtilisateur()
                .queryForObject(
                    "SELECT count(*) FROM ecole.journal_audit WHERE action = 'MODE_APPEL_MODIFIE'"
                        + " AND id_cible = ?",
                    Integer.class,
                    elementaire))
        .isEqualTo(1);
  }
}
