package sn.ecole.communication;

import static org.assertj.core.api.Assertions.assertThat;
import static sn.ecole.Fixtures.CENSEUR_A;
import static sn.ecole.Fixtures.COMPTABLE_A;
import static sn.ecole.Fixtures.DIRECTEUR_A;
import static sn.ecole.Fixtures.DIRECTEUR_B;
import static sn.ecole.Fixtures.ELEVE_A;
import static sn.ecole.Fixtures.PARENT_A;
import static sn.ecole.Fixtures.SECRETARIAT_A;
import static sn.ecole.Fixtures.SURVEILLANT_A;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import sn.ecole.shared.application.RelaisOutbox;
import sn.ecole.viescolaire.TestAppels;
import tools.jackson.databind.JsonNode;

/**
 * SMS d'absence : délai, correction avant l'envoi, un seul par jour, heures sans envoi, responsable
 * écarté, droits et isolement. L'horloge est au mercredi 4 novembre 2026, 10 h.
 */
class NotificationsApiTest extends TestAppels {

  private static final String URL = "/api/v1/notifications";

  @Autowired RelaisOutbox relais;

  private UUID lienMere;
  private JsonNode premier;

  @BeforeEach
  void unResponsable() throws Exception {
    superUtilisateur().execute("TRUNCATE ecole.outbox_event");
    superUtilisateur().execute("TRUNCATE ecole.notification");
    superUtilisateur().execute("TRUNCATE ecole.reglage_notifications");
    assertThat(regler(-1, true, 1000).statut()).isEqualTo(200);
    lienMere = responsable(awa, "Seynabou", "771234501", true);
    premier = seance(JOUR, sixiemeA, "08:00");
  }

  private Reponse regler(int version, boolean actif, int plafond) throws Exception {
    return put(
        DIRECTEUR_A,
        A,
        URL + "/reglages",
        version,
        corps("actif", actif, "plafondMensuel", plafond));
  }

  private List<String> types() throws Exception {
    List<String> types = new ArrayList<>();
    messages().forEach(m -> types.add(m.path("type").asText() + " " + m.path("statut").asText()));
    return types;
  }

  private Object awaAbsente() {
    return saisie(List.of(ligne(awa, "ABSENT", null), present(binta), present(cheikh)));
  }

  /** Le délai est écoulé : prépare les messages, puis les envoie. */
  private void delaiEcoule() {
    superUtilisateur()
        .update(
            "UPDATE ecole.outbox_event SET prochaine_tentative_le = now() - interval '1 second'"
                + " WHERE traite_le IS NULL");
    relais.traiterTout();
    relais.traiterTout();
  }

  private JsonNode messages() throws Exception {
    Reponse r = get(DIRECTEUR_A, A, URL + "?date=" + JOUR);
    assertThat(r.statut()).as(r.corps().toString()).isEqualTo(200);
    assertThat(r.brut().getHeader("Cache-Control")).contains("no-store");
    return r.corps().path("messages");
  }

  @Test
  void unAbsentPrevientSonResponsableApresLeDelai() throws Exception {
    assertThat(faire(ENSEIGNANT, premier, awaAbsente()).statut()).isEqualTo(200);
    relais.traiterTout();
    assertThat(messages()).as("avant le délai").isEmpty();

    delaiEcoule();
    JsonNode messages = messages();
    assertThat(messages).hasSize(1);
    JsonNode m = messages.get(0);
    assertThat(m.path("statut").asText()).isEqualTo("ENVOYEE");
    assertThat(m.path("simulee").asBoolean()).isTrue();
    assertThat(m.path("finTelephone").asText()).isEqualTo("01");
    assertThat(m.path("texte").asText())
        .contains("Awa est notée absente ce matin, à 8h.")
        .doesNotContain("Alpha");
    // Le téléphone n'est recopié nulle part.
    assertThat(
            superUtilisateur()
                .queryForObject(
                    "SELECT count(*) FROM ecole.notification n"
                        + " WHERE row_to_json(n)::text LIKE '%771234501%'",
                    Integer.class))
        .isZero();
  }

  @Test
  void uneErreurCorrigeeAvantLeDelaiNePrevientPersonne() throws Exception {
    JsonNode fait = faire(ENSEIGNANT, premier, awaAbsente()).corps();
    assertThat(corriger(ENSEIGNANT, premier, fait, tousPresents()).statut()).isEqualTo(200);
    delaiEcoule();
    assertThat(messages()).isEmpty();
  }

  @Test
  void unSeulMessageParJourMemePourPlusieursCours() throws Exception {
    faire(ENSEIGNANT, premier, awaAbsente());
    faire(COLLEGUE, seance(JOUR, sixiemeA, "10:00"), awaAbsente());
    delaiEcoule();
    assertThat(messages()).hasSize(1);
  }

  @Test
  void uneSeanceAnnuleeNePrevientPersonne() throws Exception {
    JsonNode svtDuJour = seance(JOUR, sixiemeA, "10:00");
    faire(COLLEGUE, svtDuJour, awaAbsente());
    assertThat(annuler(DIRECTEUR_A, svtDuJour, corps("motif", "Panne")).statut()).isEqualTo(200);
    delaiEcoule();
    assertThat(messages()).isEmpty();
  }

  @Test
  void rienNePartLaNuit() throws Exception {
    faire(ENSEIGNANT, premier, awaAbsente());
    horloge.avancer(Duration.ofHours(11));
    delaiEcoule();
    assertThat(messages()).isEmpty();
  }

  @Test
  void rienNePartLeLendemain() throws Exception {
    faire(ENSEIGNANT, premier, awaAbsente());
    horloge.avancer(Duration.ofDays(1));
    delaiEcoule();
    assertThat(messages()).isEmpty();
  }

  @Test
  void unAbsentAjouteParUneCorrectionAttendSonPropreDelai() throws Exception {
    responsable(binta, "Khady", "771234507", true);
    JsonNode fait = faire(ENSEIGNANT, premier, awaAbsente()).corps();
    // L'appel date de 30 minutes ; la correction vient d'arriver.
    superUtilisateur()
        .update(
            "UPDATE ecole.outbox_event SET cree_le = now() - interval '30 minutes',"
                + " prochaine_tentative_le = now() - interval '1 second'");
    superUtilisateur()
        .update("UPDATE ecole.presence SET modifie_le = now() - interval '30 minutes'");
    Object avecBinta =
        saisie(List.of(ligne(awa, "ABSENT", null), ligne(binta, "ABSENT", null), present(cheikh)));
    assertThat(corriger(ENSEIGNANT, premier, fait, avecBinta).statut()).isEqualTo(200);
    relais.traiterTout();
    assertThat(messages()).hasSize(1);
    delaiEcoule();
    assertThat(messages()).hasSize(2);
  }

  @Test
  void uneCorrectionEntreLaPreparationEtLEnvoiLAnnule() throws Exception {
    JsonNode fait = faire(ENSEIGNANT, premier, awaAbsente()).corps();
    superUtilisateur()
        .update("UPDATE ecole.outbox_event SET prochaine_tentative_le = now() - interval '1 s'");
    relais.traiterTout();
    assertThat(messages().get(0).path("statut").asText()).isEqualTo("EN_ATTENTE");
    assertThat(corriger(ENSEIGNANT, premier, fait, tousPresents()).statut()).isEqualTo(200);
    relais.traiterTout();
    assertThat(messages().get(0).path("statut").asText()).isEqualTo("ANNULEE");
  }

  @Test
  void deuxFichesAuMemeNumeroDonnentUnSeulMessage() throws Exception {
    responsable(awa, "Doublon", "771234501", false);
    faire(ENSEIGNANT, premier, awaAbsente());
    delaiEcoule();
    assertThat(messages()).hasSize(1);
  }

  @Test
  void uneSaisieDuLendemainNePrevientPersonne() throws Exception {
    horloge.avancer(Duration.ofDays(1));
    Object saisie =
        corps(
            "presences",
            List.of(ligne(awa, "ABSENT", null), present(binta), present(cheikh)),
            "motif",
            "Liste papier");
    assertThat(faire(DIRECTEUR_A, premier, saisie).statut()).isEqualTo(200);
    delaiEcoule();
    assertThat(messages()).isEmpty();
  }

  @Test
  void unResponsableEcarteNeRecoitRien() throws Exception {
    superUtilisateur()
        .update(
            "UPDATE ecole.lien_parental SET acces_espace_parent = false,"
                + " recoit_notifications = false WHERE id = ?",
            lienMere);
    faire(ENSEIGNANT, premier, awaAbsente());
    delaiEcoule();
    assertThat(messages()).isEmpty();
  }

  @Test
  void seulLeDirecteurLitLesMessages() throws Exception {
    for (UUID qui :
        List.of(
            CENSEUR_A, SECRETARIAT_A, COMPTABLE_A, SURVEILLANT_A, ENSEIGNANT, PARENT_A, ELEVE_A)) {
      assertThat(get(qui, A, URL).code()).isEqualTo("ACCES_REFUSE");
      assertThat(get(qui, A, URL + "/reglages").code()).isEqualTo("ACCES_REFUSE");
      assertThat(
              put(qui, A, URL + "/reglages", 0, corps("actif", true, "plafondMensuel", 5)).code())
          .isEqualTo("ACCES_REFUSE");
    }
  }

  @Test
  void lEcoleBNeVoitPasLesMessagesDeA() throws Exception {
    faire(ENSEIGNANT, premier, awaAbsente());
    delaiEcoule();
    assertThat(messages()).hasSize(1);
    Reponse r = get(DIRECTEUR_B, B, URL + "?date=" + JOUR);
    assertThat(r.statut()).isEqualTo(200);
    assertThat(r.corps().path("messages")).isEmpty();
    // Le réglage et la consommation de A ne se voient pas non plus.
    JsonNode reglages = get(DIRECTEUR_B, B, URL + "/reglages").corps();
    assertThat(reglages.path("actif").asBoolean()).isFalse();
    assertThat(reglages.path("consommes").asInt()).isZero();
    assertThat(reglages.path("version").asInt()).isEqualTo(-1);
  }

  @Test
  void sansActivationAucunMessageNEstPrepare() throws Exception {
    assertThat(regler(0, false, 1000).statut()).isEqualTo(200);
    faire(ENSEIGNANT, premier, awaAbsente());
    delaiEcoule();
    assertThat(messages()).isEmpty();
  }

  @Test
  void leReglageSuitLaVersionLueEtSeJournalise() throws Exception {
    assertThat(regler(-1, true, 10).code()).isEqualTo("CONFLIT_VERSION");
    assertThat(regler(0, true, 0).code()).isEqualTo("PLAFOND_INVALIDE");
    Reponse r = regler(0, true, 200);
    assertThat(r.corps().path("version").asInt()).isEqualTo(1);
    assertThat(r.corps().path("plafondMensuel").asInt()).isEqualTo(200);
    assertThat(
            superUtilisateur()
                .queryForObject(
                    "SELECT count(*) FROM ecole.journal_audit"
                        + " WHERE action = 'NOTIFICATIONS_REGLEES'"
                        + " AND details::text LIKE '%200%'",
                    Integer.class))
        .isPositive();
  }

  @Test
  void auPlafondLAbsenceNePartPasMaisLaCorrectionPasse() throws Exception {
    responsable(binta, "Khady", "771234507", true);
    assertThat(regler(0, true, 1).statut()).isEqualTo(200);
    JsonNode fait = faire(ENSEIGNANT, premier, awaAbsente()).corps();
    delaiEcoule();
    JsonNode reglages = get(DIRECTEUR_A, A, URL + "/reglages").corps();
    assertThat(reglages.path("consommes").asInt()).isEqualTo(1);
    assertThat(reglages.path("niveau").asText()).isEqualTo("ATTEINT");

    Object bintaAbsente =
        saisie(List.of(present(awa), ligne(binta, "ABSENT", null), present(cheikh)));
    assertThat(corriger(ENSEIGNANT, premier, fait, bintaAbsente).statut()).isEqualTo(200);
    delaiEcoule();
    assertThat(types())
        .containsExactlyInAnyOrder("ABSENCE ENVOYEE", "CORRECTION ENVOYEE", "ABSENCE PLAFOND");
  }

  @Test
  void uneErreurApresLEnvoiRassureLaFamilleUneSeuleFois() throws Exception {
    JsonNode fait = faire(ENSEIGNANT, premier, awaAbsente()).corps();
    delaiEcoule();
    JsonNode corrige = corriger(ENSEIGNANT, premier, fait, tousPresents()).corps();
    delaiEcoule();
    assertThat(types()).containsExactlyInAnyOrder("ABSENCE ENVOYEE", "CORRECTION ENVOYEE");

    // Un autre changement de l'appel n'en renvoie pas.
    Object bintaEnRetard =
        saisie(List.of(present(awa), ligne(binta, "RETARD", "08:20"), present(cheikh)));
    assertThat(corriger(ENSEIGNANT, premier, corrige, bintaEnRetard).statut()).isEqualTo(200);
    delaiEcoule();
    assertThat(messages()).hasSize(2);
  }

  @Test
  void uneArriveeEnRetardApresLEnvoiEstAnnoncee() throws Exception {
    JsonNode fait = faire(ENSEIGNANT, premier, awaAbsente()).corps();
    delaiEcoule();
    Object arrivee =
        saisie(List.of(ligne(awa, "RETARD", "08:40"), present(binta), present(cheikh)));
    assertThat(corriger(ENSEIGNANT, premier, fait, arrivee).statut()).isEqualTo(200);
    delaiEcoule();
    assertThat(messages())
        .extracting(m -> m.path("texte").asText())
        .anyMatch(texte -> texte.contains("Awa est arrivée ce matin, à 8h40."));
  }

  @Test
  void unEleveEncoreAbsentAilleursNEstPasAnnoncePresent() throws Exception {
    JsonNode fait = faire(ENSEIGNANT, premier, awaAbsente()).corps();
    faire(COLLEGUE, seance(JOUR, sixiemeA, "10:00"), awaAbsente());
    delaiEcoule();
    assertThat(corriger(ENSEIGNANT, premier, fait, tousPresents()).statut()).isEqualTo(200);
    delaiEcoule();
    assertThat(types()).containsExactly("ABSENCE ENVOYEE");
  }

  @Test
  void uneAbsenceApresUneCorrectionEstAnnonceeDeNouveau() throws Exception {
    JsonNode fait = faire(ENSEIGNANT, premier, awaAbsente()).corps();
    delaiEcoule();
    corriger(ENSEIGNANT, premier, fait, tousPresents());
    delaiEcoule();
    faire(COLLEGUE, seance(JOUR, sixiemeA, "10:00"), awaAbsente());
    delaiEcoule();
    assertThat(types())
        .containsExactlyInAnyOrder("ABSENCE ENVOYEE", "CORRECTION ENVOYEE", "ABSENCE ENVOYEE");
  }

  @Test
  void auPlafondUneFamilleRassureeEstPrevenueDUneNouvelleAbsence() throws Exception {
    assertThat(regler(0, true, 1).statut()).isEqualTo(200);
    JsonNode fait = faire(ENSEIGNANT, premier, awaAbsente()).corps();
    delaiEcoule();
    corriger(ENSEIGNANT, premier, fait, tousPresents());
    delaiEcoule();
    faire(COLLEGUE, seance(JOUR, sixiemeA, "10:00"), awaAbsente());
    delaiEcoule();
    assertThat(types())
        .containsExactlyInAnyOrder("ABSENCE ENVOYEE", "CORRECTION ENVOYEE", "ABSENCE ENVOYEE");
  }

  @Test
  void lePlafondReleveLAbsenceSuivanteDuJourPart() throws Exception {
    responsable(binta, "Khady", "771234507", true);
    assertThat(regler(0, true, 1).statut()).isEqualTo(200);
    Object deuxAbsentes =
        saisie(List.of(ligne(awa, "ABSENT", null), ligne(binta, "ABSENT", null), present(cheikh)));
    faire(ENSEIGNANT, premier, deuxAbsentes);
    delaiEcoule();
    assertThat(types()).containsExactlyInAnyOrder("ABSENCE ENVOYEE", "ABSENCE PLAFOND");

    assertThat(regler(1, true, 100).statut()).isEqualTo(200);
    faire(COLLEGUE, seance(JOUR, sixiemeA, "10:00"), deuxAbsentes);
    delaiEcoule();
    assertThat(types())
        .containsExactlyInAnyOrder("ABSENCE ENVOYEE", "ABSENCE PLAFOND", "ABSENCE ENVOYEE");
  }

  @Test
  void leReglageDeBNeChangePasCeluiDeA() throws Exception {
    Reponse r =
        put(DIRECTEUR_B, B, URL + "/reglages", -1, corps("actif", false, "plafondMensuel", 7));
    assertThat(r.statut()).as(r.corps().toString()).isEqualTo(200);
    JsonNode deA = get(DIRECTEUR_A, A, URL + "/reglages").corps();
    assertThat(deA.path("actif").asBoolean()).isTrue();
    assertThat(deA.path("plafondMensuel").asInt()).isEqualTo(1000);
  }
}
