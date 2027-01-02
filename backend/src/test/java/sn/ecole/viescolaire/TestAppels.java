package sn.ecole.viescolaire;

import static org.assertj.core.api.Assertions.assertThat;
import static sn.ecole.Fixtures.DIRECTEUR_A;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import sn.ecole.Fixtures;
import sn.ecole.emploidutemps.TestEmploiDuTemps;
import tools.jackson.databind.JsonNode;

/** Classe de 6e A avec trois élèves fictifs et son emploi du temps, pour les tests d'appel. */
public abstract class TestAppels extends TestEmploiDuTemps {

  /** Enseignant sans affectation : remplaçant d'une séance. */
  protected static final UUID REMPLACANT = UUID.fromString("01930000-0000-7000-8000-0000000001e4");

  protected UUID awa;
  protected UUID binta;
  protected UUID cheikh;

  @BeforeEach
  void classe() throws Exception {
    superUtilisateur().execute("TRUNCATE ecole.eleve CASCADE");
    emploiDuTempsDeLaSixiemeA();
    Fixtures.appartenance(superUtilisateur(), A, REMPLACANT, "ENSEIGNANT");
    // Dans le désordre : la feuille les range par nom.
    cheikh = inscrire("Cheikh", "Trois-Fictif", sixiemeA);
    awa = inscrire("Awa", "Alpha-Fictif", sixiemeA);
    binta = inscrire("Binta", "Beta-Fictif", sixiemeA);
  }

  /** Crée un élève fictif, l'inscrit dans la classe et renvoie l'id de son inscription. */
  protected UUID inscrire(String prenoms, String nom, UUID classe) throws Exception {
    Reponse eleve =
        post(
            DIRECTEUR_A,
            A,
            "/api/v1/eleves",
            corps(
                "prenoms", prenoms,
                "nom", nom,
                "sexe", "F",
                "dateNaissance", "2014-05-14",
                "lieuNaissance", "Ville Fictive",
                "nationalite", "SN"));
    assertThat(eleve.statut()).as(eleve.corps().toString()).isEqualTo(201);
    Reponse inscription =
        post(
            DIRECTEUR_A,
            A,
            "/api/v1/inscriptions",
            corps(
                "eleveId",
                eleve.id(),
                "classeId",
                classe,
                "statut",
                "INSCRIT",
                "redoublant",
                false,
                "optionIds",
                List.of()));
    assertThat(inscription.statut()).as(inscription.corps().toString()).isEqualTo(201);
    return inscription.id();
  }

  protected static String url(JsonNode seance) {
    return "/api/v1/seances/" + seance.path("id").asText() + "/appel";
  }

  protected static Map<String, Object> ligne(UUID inscription, String statut, String heure) {
    Map<String, Object> l = new LinkedHashMap<>();
    l.put("inscriptionId", inscription);
    l.put("statut", statut);
    if (heure != null) {
      l.put("heureArrivee", heure);
    }
    return l;
  }

  protected static Map<String, Object> present(UUID inscription) {
    return ligne(inscription, "PRESENT", null);
  }

  protected static Map<String, Object> saisie(List<Map<String, Object>> lignes) {
    return corps("presences", lignes);
  }

  protected Map<String, Object> tousPresents() {
    return saisie(List.of(present(awa), present(binta), present(cheikh)));
  }

  protected Reponse faire(UUID qui, UUID ecole, JsonNode seance, UUID cle, Object corps)
      throws Exception {
    return executer(
        MockMvcRequestBuilders.post(url(seance))
            .header("Idempotency-Key", cle.toString())
            .contentType(MediaType.APPLICATION_JSON)
            .content(JSON.writeValueAsString(corps)),
        qui,
        ecole);
  }

  protected Reponse faire(UUID qui, JsonNode seance, Object corps) throws Exception {
    return faire(qui, A, seance, UUID.randomUUID(), corps);
  }

  protected Reponse corriger(UUID qui, JsonNode seance, JsonNode lu, Object corps)
      throws Exception {
    return envoyer(HttpMethod.PUT, qui, url(seance), lu, corps);
  }

  protected static List<String> statuts(JsonNode feuille) {
    List<String> statuts = new ArrayList<>();
    for (JsonNode e : feuille.path("eleves")) {
      statuts.add(e.path("statut").asText());
    }
    return statuts;
  }

  protected int compter(String table) {
    return superUtilisateur().queryForObject("SELECT count(*) FROM ecole." + table, Integer.class);
  }

  protected List<String> journal(String action, JsonNode seance) {
    return superUtilisateur()
        .queryForList(
            "SELECT details::text FROM ecole.journal_audit WHERE action = ? AND id_cible = ?",
            String.class,
            action,
            UUID.fromString(seance.path("id").asText()));
  }

  /** Rattache un responsable fictif à l'élève de cette inscription et renvoie l'id du lien. */
  protected UUID responsable(UUID inscription, String prenoms, String telephone, boolean urgence)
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
}
