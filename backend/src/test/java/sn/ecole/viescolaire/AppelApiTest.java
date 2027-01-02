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
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import sn.ecole.Fixtures;
import tools.jackson.databind.JsonNode;

/**
 * Appel d'une séance par son enseignant : feuille, saisie rejouée sans effet, corrections du jour,
 * heures d'ouverture, demi-groupe, remplaçant, droits et isolement. L'horloge est au mercredi 4
 * novembre 2026, 10 h : les maths de 8 h sont finies, la SVT commence.
 */
class AppelApiTest extends TestAppels {

  @Test
  void laFeuilleListeLaClasseParNomToutLeMondePresent() throws Exception {
    JsonNode maths = seance(JOUR, sixiemeA, "08:00");
    Reponse r = get(ENSEIGNANT, A, url(maths));
    assertThat(r.statut()).as(r.corps().toString()).isEqualTo(200);
    JsonNode f = r.corps();
    assertThat(f.path("classe").asText()).isEqualTo("6E A");
    assertThat(f.path("matiere").asText()).isEqualTo("Mathématiques");
    assertThat(f.path("etat").asText()).isEqualTo("EN_RETARD");
    assertThat(f.path("modifiable").asBoolean()).isTrue();
    assertThat(f.path("version").isNull()).isTrue();
    assertThat(r.etag()).isNull();
    assertThat(f.path("eleves"))
        .extracting(e -> e.path("inscriptionId").asText())
        .containsExactly(awa.toString(), binta.toString(), cheikh.toString());
    assertThat(statuts(f)).containsOnly("PRESENT");
    assertThat(r.brut().getHeader("Cache-Control")).contains("no-store");
    // Rien de plus que de quoi reconnaître l'élève.
    assertThat(f.path("eleves").get(0).propertyNames())
        .containsExactlyInAnyOrder(
            "inscriptionId", "matricule", "prenoms", "nom", "photoUrl", "statut", "heureArrivee");

    // La SVT commence à 10 h : à faire, pas encore en retard.
    JsonNode svtDuJour = seance(JOUR, sixiemeA, "10:00");
    assertThat(get(COLLEGUE, A, url(svtDuJour)).corps().path("etat").asText()).isEqualTo("A_FAIRE");
  }

  @Test
  void lEnseignantFaitLAppelEtUneSaisieRejoueeNeChangeRien() throws Exception {
    JsonNode maths = seance(JOUR, sixiemeA, "08:00");
    Map<String, Object> corps =
        saisie(
            List.of(ligne(awa, "ABSENT", null), ligne(binta, "RETARD", "08:20"), present(cheikh)));
    UUID cle = UUID.randomUUID();
    Reponse r = faire(ENSEIGNANT, A, maths, cle, corps);
    assertThat(r.statut()).as(r.corps().toString()).isEqualTo(200);
    assertThat(r.corps().path("etat").asText()).isEqualTo("FAIT");
    assertThat(r.corps().path("faitLe").isNull()).isFalse();
    assertThat(r.etag()).isEqualTo("\"" + r.version() + "\"");
    assertThat(statuts(r.corps())).containsExactly("ABSENT", "RETARD", "PRESENT");
    assertThat(r.corps().path("eleves").get(1).path("heureArrivee").asText()).startsWith("08:20");

    // Rejouée à l'identique (réseau coupé avant la réponse) : même appel.
    Reponse rejouee = faire(ENSEIGNANT, A, maths, cle, corps);
    assertThat(rejouee.statut()).isEqualTo(200);
    assertThat(statuts(rejouee.corps())).containsExactly("ABSENT", "RETARD", "PRESENT");
    assertThat(compter("appel")).isEqualTo(1);
    assertThat(compter("presence")).isEqualTo(3);
    // Modifiée avant d'être renvoyée : refusée, jamais ignorée en silence.
    assertThat(faire(ENSEIGNANT, A, maths, cle, tousPresents()).code())
        .isEqualTo("APPEL_DEJA_FAIT");
    assertThat(faire(ENSEIGNANT, maths, corps).code()).isEqualTo("APPEL_DEJA_FAIT");

    JsonNode resumes = get(ENSEIGNANT, A, "/api/v1/moi/appels").corps();
    assertThat(resumes).hasSize(1);
    JsonNode resume = resumes.get(0);
    assertThat(resume.path("seanceId").asText()).isEqualTo(maths.path("id").asText());
    assertThat(resume.path("etat").asText()).isEqualTo("FAIT");
    assertThat(resume.path("absents").asInt()).isEqualTo(1);
    assertThat(resume.path("retards").asInt()).isEqualTo(1);
    assertThat(journal("APPEL_FAIT", maths))
        .singleElement()
        .satisfies(d -> assertThat(d).contains("\"absents\": 1").doesNotContain("Fictif"));
  }

  @Test
  void deuxSaisiesSimultaneesNeFontQuUnAppel() throws Exception {
    JsonNode maths = seance(JOUR, sixiemeA, "08:00");
    UUID cle = UUID.randomUUID();
    ExecutorService pool = Executors.newFixedThreadPool(2);
    CountDownLatch depart = new CountDownLatch(1);
    try {
      List<Future<Integer>> envois = new ArrayList<>();
      for (int i = 0; i < 2; i++) {
        Callable<Integer> envoi =
            () -> {
              depart.await();
              return faire(ENSEIGNANT, A, maths, cle, tousPresents()).statut();
            };
        envois.add(pool.submit(envoi));
      }
      depart.countDown();
      for (Future<Integer> f : envois) {
        assertThat(f.get()).isEqualTo(200);
      }
    } finally {
      pool.shutdownNow();
    }
    assertThat(compter("appel")).isEqualTo(1);
    assertThat(compter("presence")).isEqualTo(3);
  }

  @Test
  void lAppelSeCorrigeLeJourMemeAvecLaVersionLue() throws Exception {
    JsonNode maths = seance(JOUR, sixiemeA, "08:00");
    JsonNode fait = faire(ENSEIGNANT, maths, tousPresents()).corps();
    // Sans changement : ni nouvelle version, ni trace.
    Reponse identique = corriger(ENSEIGNANT, maths, fait, tousPresents());
    assertThat(identique.version()).isEqualTo(fait.path("version").asInt());
    assertThat(journal("APPEL_CORRIGE", maths)).isEmpty();

    Map<String, Object> correction =
        saisie(List.of(ligne(awa, "RETARD", "08:10"), present(binta), present(cheikh)));
    Reponse r = corriger(ENSEIGNANT, maths, fait, correction);
    assertThat(r.statut()).as(r.corps().toString()).isEqualTo(200);
    assertThat(statuts(r.corps())).containsExactly("RETARD", "PRESENT", "PRESENT");
    assertThat(r.version()).isGreaterThan(fait.path("version").asInt());
    assertThat(corriger(ENSEIGNANT, maths, fait, tousPresents()).code())
        .isEqualTo("CONFLIT_VERSION");
    List<String> traces = journal("APPEL_CORRIGE", maths);
    assertThat(traces).hasSize(1);
    assertThat(traces.getFirst())
        .contains(awa.toString(), "RETARD 08:10")
        .doesNotContain(binta.toString(), "Fictif");

    // Le lendemain : lecture seule.
    horloge.avancer(Duration.ofDays(1));
    assertThat(corriger(ENSEIGNANT, maths, r.corps(), tousPresents()).code())
        .isEqualTo("APPEL_CLOS");
    JsonNode relu = get(ENSEIGNANT, A, url(maths)).corps();
    assertThat(relu.path("etat").asText()).isEqualTo("FAIT");
    assertThat(relu.path("modifiable").asBoolean()).isFalse();
  }

  @Test
  void corrigerAvantDeFaireEstRefuse() throws Exception {
    JsonNode maths = seance(JOUR, sixiemeA, "08:00");
    assertThat(corriger(ENSEIGNANT, maths, maths, tousPresents()).code())
        .isEqualTo("APPEL_NON_FAIT");
  }

  @Test
  void lAppelOuvreDixMinutesAvantLaSeanceEtFermeAvecLaJournee() throws Exception {
    JsonNode jeudi = seance(DEMAIN, sixiemeA, "15:00");
    assertThat(faire(ENSEIGNANT, jeudi, tousPresents()).code()).isEqualTo("APPEL_PAS_OUVERT");
    horloge.avancer(Duration.ofDays(1).plusHours(4).plusMinutes(49)); // jeudi, 14 h 49
    assertThat(faire(ENSEIGNANT, jeudi, tousPresents()).code()).isEqualTo("APPEL_PAS_OUVERT");
    horloge.avancer(Duration.ofMinutes(1));
    assertThat(faire(ENSEIGNANT, jeudi, tousPresents()).statut()).isEqualTo(200);

    JsonNode huit = seance(DEMAIN, sixiemeA, "08:00");
    horloge.avancer(Duration.ofDays(1)); // vendredi
    assertThat(faire(ENSEIGNANT, huit, tousPresents()).code()).isEqualTo("APPEL_CLOS");
    assertThat(get(ENSEIGNANT, A, url(huit)).corps().path("etat").asText()).isEqualTo("NON_FAIT");
  }

  @Test
  void uneSeanceAnnuleeNAttendAucunAppel() throws Exception {
    JsonNode svtDuJour = seance(JOUR, sixiemeA, "10:00");
    assertThat(annuler(DIRECTEUR_A, svtDuJour, corps("motif", "Panne")).statut()).isEqualTo(200);
    JsonNode f = get(COLLEGUE, A, url(svtDuJour)).corps();
    assertThat(f.path("etat").asText()).isEqualTo("ANNULE");
    assertThat(f.path("modifiable").asBoolean()).isFalse();
    assertThat(f.path("eleves")).isEmpty();
    assertThat(faire(COLLEGUE, svtDuJour, tousPresents()).code()).isEqualTo("SEANCE_ANNULEE");
  }

  @Test
  void uneSaisieIncompleteOuIncoherenteEstRefusee() throws Exception {
    JsonNode maths = seance(JOUR, sixiemeA, "08:00");
    assertThat(faire(ENSEIGNANT, maths, saisie(List.of(present(awa), present(binta)))).code())
        .isEqualTo("LISTE_MODIFIEE");
    assertThat(
            faire(
                    ENSEIGNANT,
                    maths,
                    saisie(List.of(present(awa), present(awa), present(binta), present(cheikh))))
                .code())
        .isEqualTo("ELEVE_EN_DOUBLE");
    assertThat(refus(maths, ligne(awa, "RETARD", null))).isEqualTo("HEURE_ARRIVEE_INVALIDE");
    assertThat(refus(maths, ligne(awa, "RETARD", "10:30"))).isEqualTo("HEURE_ARRIVEE_INVALIDE");
    assertThat(refus(maths, ligne(awa, "HORS_GROUPE", null))).isEqualTo("STATUT_INVALIDE");
    assertThat(refus(maths, ligne(awa, null, null))).isEqualTo("VALIDATION");
    assertThat(faire(ENSEIGNANT, maths, corps()).code()).isEqualTo("VALIDATION");
    assertThat(compter("appel")).isZero();
  }

  private String refus(JsonNode seance, Map<String, Object> ligneDAwa) throws Exception {
    return faire(ENSEIGNANT, seance, saisie(List.of(ligneDAwa, present(binta), present(cheikh))))
        .code();
  }

  @Test
  void unEleveEntreApresLAppelSAjouteALaCorrection() throws Exception {
    JsonNode maths = seance(JOUR, sixiemeA, "08:00");
    JsonNode fait = faire(ENSEIGNANT, maths, tousPresents()).corps();
    UUID demba = inscrire("Demba", "Quatre-Fictif", sixiemeA);
    JsonNode relu = get(ENSEIGNANT, A, url(maths)).corps();
    assertThat(statuts(relu)).hasSize(4);
    assertThat(corriger(ENSEIGNANT, maths, fait, tousPresents()).code())
        .isEqualTo("LISTE_MODIFIEE");
    Reponse r =
        corriger(
            ENSEIGNANT,
            maths,
            fait,
            saisie(
                List.of(
                    present(awa), present(binta), present(cheikh), ligne(demba, "ABSENT", null))));
    assertThat(r.statut()).as(r.corps().toString()).isEqualTo(200);
    assertThat(compter("presence")).isEqualTo(4);
  }

  @Test
  void leDemiGroupeEstRetenuDUnCoursALAutre() throws Exception {
    affecter("ENSEIGNEMENT", COLLEGUE, sixiemeB, esp);
    UUID fatou = inscrire("Fatou", "Alpha-Fictif", sixiemeB);
    UUID gora = inscrire("Gora", "Beta-Fictif", sixiemeB);
    publie(
        sixiemeB,
        0,
        JOUR,
        List.of(
            cours("WEDNESDAY", m8, esp, "Espagnol", null),
            cours("THURSDAY", m8, esp, "Espagnol", null)));
    JsonNode mercredi = seance(JOUR, sixiemeB, "08:00");
    Reponse r =
        faire(
            COLLEGUE, mercredi, saisie(List.of(present(fatou), ligne(gora, "HORS_GROUPE", null))));
    assertThat(r.statut()).as(r.corps().toString()).isEqualTo(200);

    horloge.avancer(Duration.ofDays(1));
    JsonNode jeudi = seance(DEMAIN, sixiemeB, "08:00");
    assertThat(statuts(get(COLLEGUE, A, url(jeudi)).corps()))
        .containsExactly("PRESENT", "HORS_GROUPE");
  }

  @Test
  void leMaitreFaitLAppelDeLaDemiJournee() throws Exception {
    UUID penda = inscrire("Penda", "Alpha-Fictif", ciA);
    JsonNode matin = seance(JOUR, ciA, "08:00");
    Reponse r = faire(MAITRE, matin, saisie(List.of(ligne(penda, "RETARD", "09:00"))));
    assertThat(r.statut()).as(r.corps().toString()).isEqualTo(200);
    assertThat(r.corps().path("matiere").isNull()).isTrue();
  }

  @Test
  void leRemplacantFaitLAppelDeSaSeanceSeulementEtLeJourMeme() throws Exception {
    JsonNode jeudi = seance(DEMAIN, sixiemeA, "15:00");
    Reponse designe =
        envoyer(
            HttpMethod.PUT,
            DIRECTEUR_A,
            "/api/v1/seances/" + jeudi.path("id").asText() + "/remplacant",
            jeudi,
            corps("remplacantId", REMPLACANT));
    assertThat(designe.statut()).as(designe.corps().toString()).isEqualTo(200);
    // La veille : il ne voit pas encore la classe.
    assertThat(get(REMPLACANT, A, url(jeudi)).code()).isEqualTo("HORS_PERIMETRE");

    horloge.avancer(Duration.ofDays(1).plusHours(5)); // jeudi, 15 h
    assertThat(get(REMPLACANT, A, url(jeudi)).corps().path("eleves")).hasSize(3);
    assertThat(faire(ENSEIGNANT, jeudi, tousPresents()).code()).isEqualTo("HORS_PERIMETRE");
    assertThat(faire(REMPLACANT, jeudi, tousPresents()).statut()).isEqualTo(200);
    // Ni l'autre séance de la classe, ni la sienne le lendemain.
    assertThat(get(REMPLACANT, A, url(seance(DEMAIN, sixiemeA, "08:00"))).code())
        .isEqualTo("HORS_PERIMETRE");
    horloge.avancer(Duration.ofDays(1));
    assertThat(get(REMPLACANT, A, url(jeudi)).code()).isEqualTo("HORS_PERIMETRE");
  }

  @Test
  void unEnseignantQuiAQuitteLaClasseNeRelitPlusSesListes() throws Exception {
    JsonNode maths = seance(JOUR, sixiemeA, "08:00");
    faire(ENSEIGNANT, maths, tousPresents());
    // Ses affectations à la classe se terminent ce soir (la fin est exclue).
    superUtilisateur()
        .update(
            "UPDATE ecole.affectation SET fin = ? WHERE utilisateur_id = ? AND classe_id = ?",
            DEMAIN,
            ENSEIGNANT,
            sixiemeA);
    assertThat(get(ENSEIGNANT, A, url(maths)).statut()).isEqualTo(200);
    horloge.avancer(Duration.ofDays(1));
    assertThat(get(ENSEIGNANT, A, url(maths)).code()).isEqualTo("HORS_PERIMETRE");
  }

  @Test
  void annuleeApresLAppelLaSeanceNeMontrePlusDeListe() throws Exception {
    JsonNode svtDuJour = seance(JOUR, sixiemeA, "10:00");
    assertThat(faire(COLLEGUE, svtDuJour, tousPresents()).statut()).isEqualTo(200);
    JsonNode annulee = annuler(DIRECTEUR_A, svtDuJour, corps("motif", "Panne")).corps();
    assertThat(annulee.path("statut").asText()).isEqualTo("ANNULEE");
    JsonNode f = get(COLLEGUE, A, url(svtDuJour)).corps();
    assertThat(f.path("etat").asText()).isEqualTo("ANNULE");
    assertThat(f.path("eleves")).isEmpty();
  }

  @Test
  void seulLEnseignantDeLaSeanceYAccede() throws Exception {
    JsonNode maths = seance(JOUR, sixiemeA, "08:00");
    for (UUID qui : List.of(SECRETARIAT_A, COMPTABLE_A, PARENT_A, ELEVE_A)) {
      assertThat(get(qui, A, url(maths)).code()).isEqualTo("ACCES_REFUSE");
      assertThat(faire(qui, maths, tousPresents()).code()).isEqualTo("ACCES_REFUSE");
      assertThat(corriger(qui, maths, maths, tousPresents()).code()).isEqualTo("ACCES_REFUSE");
      assertThat(get(qui, A, "/api/v1/moi/appels").code()).isEqualTo("ACCES_REFUSE");
    }
    for (UUID qui : List.of(DIRECTEUR_A, CENSEUR_A, SURVEILLANT_A)) {
      assertThat(get(qui, A, "/api/v1/moi/appels").code()).isEqualTo("ACCES_REFUSE");
    }
    // Un collègue de la même classe : même refus que pour une séance inconnue.
    Reponse collegue = get(COLLEGUE, A, url(maths));
    Reponse inconnue = get(ENSEIGNANT, A, "/api/v1/seances/" + UUID.randomUUID() + "/appel");
    assertThat(collegue.code()).isEqualTo("HORS_PERIMETRE");
    assertThat(inconnue.statut() + inconnue.code() + inconnue.corps().path("detail"))
        .isEqualTo(collegue.statut() + collegue.code() + collegue.corps().path("detail"));
    assertThat(faire(COLLEGUE, maths, tousPresents()).code()).isEqualTo("HORS_PERIMETRE");
    assertThat(corriger(COLLEGUE, maths, maths, tousPresents()).code()).isEqualTo("HORS_PERIMETRE");
  }

  @Test
  void lEcoleBNeVoitNiNeFaitLAppelDeA() throws Exception {
    // Le même compte, enseignant dans les deux écoles.
    Fixtures.appartenance(superUtilisateur(), B, ENSEIGNANT, "ENSEIGNANT");
    JsonNode maths = seance(JOUR, sixiemeA, "08:00");
    JsonNode fait = faire(ENSEIGNANT, maths, tousPresents()).corps();
    assertThat(get(ENSEIGNANT, B, url(maths)).code()).isEqualTo("HORS_PERIMETRE");
    assertThat(faire(ENSEIGNANT, B, maths, UUID.randomUUID(), tousPresents()).code())
        .isEqualTo("HORS_PERIMETRE");
    assertThat(put(ENSEIGNANT, B, url(maths), fait.path("version").asInt(), tousPresents()).code())
        .isEqualTo("HORS_PERIMETRE");
    assertThat(get(ENSEIGNANT, B, "/api/v1/moi/appels").corps()).isEmpty();
  }
}
