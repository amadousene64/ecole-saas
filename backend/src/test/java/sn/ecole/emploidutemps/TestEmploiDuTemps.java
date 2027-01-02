package sn.ecole.emploidutemps;

import static org.assertj.core.api.Assertions.assertThat;
import static sn.ecole.Fixtures.DIRECTEUR_A;
import static sn.ecole.Fixtures.ENSEIGNANT_A_PARENT_B;
import static sn.ecole.Fixtures.SURVEILLANT_A;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import sn.ecole.Fixtures;
import sn.ecole.etablissement.TestEtablissement;
import tools.jackson.databind.JsonNode;

/**
 * Structure commune aux tests de l'emploi du temps : année ouverte, deux classes de 6e (moyen,
 * appel par séance) et une classe de CI (élémentaire, appel par demi-journée), grilles horaires,
 * affectations. L'horloge est fixée au mercredi 4 novembre 2026, 10 h.
 */
public abstract class TestEmploiDuTemps extends TestEtablissement {

  protected static final UUID ENSEIGNANT = ENSEIGNANT_A_PARENT_B;

  /** Deuxième enseignant de l'école A (SVT en 6e A) ; sert aussi de remplaçant. */
  protected static final UUID COLLEGUE = UUID.fromString("01930000-0000-7000-8000-0000000001e2");

  /** Maître titulaire du CI A. */
  protected static final UUID MAITRE = UUID.fromString("01930000-0000-7000-8000-0000000001e3");

  protected static final LocalDate RENTREE = LocalDate.of(2026, 10, 5);

  /** Mercredi. */
  protected static final LocalDate JOUR = LocalDate.of(2026, 11, 4);

  /** Jeudi. */
  protected static final LocalDate DEMAIN = JOUR.plusDays(1);

  protected UUID annee;
  protected UUID moyen;
  protected UUID elementaire;
  protected UUID m8;
  protected UUID m10;
  protected UUID m15;
  protected UUID e8;
  protected UUID e1030;
  protected UUID e15;
  protected UUID salle1;
  protected UUID salle2;
  protected UUID sixiemeA;
  protected UUID sixiemeB;
  protected UUID ciA;
  protected UUID maths;
  protected UUID svt;
  protected UUID esp;
  protected UUID ar;

  @BeforeEach
  void structure() throws Exception {
    horloge.fixer(JOUR);
    Fixtures.appartenance(superUtilisateur(), A, COLLEGUE, "ENSEIGNANT");
    Fixtures.appartenance(superUtilisateur(), A, MAITRE, "ENSEIGNANT");
    annee = creerEtOuvrirAnnee(DIRECTEUR_A, A);
    moyen = cycle(DIRECTEUR_A, A, "MOYEN");
    elementaire = cycle(DIRECTEUR_A, A, "ELEMENTAIRE");
    List<String> semaine = List.of("MONDAY", "TUESDAY", "WEDNESDAY", "THURSDAY", "FRIDAY");
    List<String> sansMercredi = List.of("MONDAY", "TUESDAY", "THURSDAY", "FRIDAY");
    m8 = creneau(moyen, "08:00", "10:00", semaine);
    m10 = creneau(moyen, "10:00", "12:00", semaine);
    m15 = creneau(moyen, "15:00", "17:00", sansMercredi);
    e8 = creneau(elementaire, "08:00", "10:00", semaine);
    e1030 = creneau(elementaire, "10:30", "12:30", semaine);
    e15 = creneau(elementaire, "15:00", "17:00", sansMercredi);
    salle1 = salle("Salle 1");
    salle2 = salle("Salle 2");
    sixiemeA = classe("6E", "6E A", salle1);
    sixiemeB = classe("6E", "6E B", salle2);
    ciA = classe("CI", "CI A", null);
    maths = matiere("MATHS");
    svt = matiere("SVT");
    esp = matiere("ESP");
    ar = matiere("AR");
    affecter("ENSEIGNEMENT", ENSEIGNANT, sixiemeA, maths);
    affecter("ENSEIGNEMENT", ENSEIGNANT, sixiemeB, maths);
    affecter("ENSEIGNEMENT", COLLEGUE, sixiemeA, svt);
    affecter("TITULAIRE", MAITRE, ciA, null);
    Reponse r =
        post(
            DIRECTEUR_A,
            A,
            "/api/v1/affectations",
            corps(
                "type",
                "SURVEILLANCE",
                "anneeId",
                annee,
                "utilisateurId",
                SURVEILLANT_A,
                "cycles",
                List.of("MOYEN"),
                "debut",
                RENTREE.toString()));
    assertThat(r.statut()).as(r.corps().toString()).isEqualTo(201);
  }

  // --- Structure ---

  protected UUID creneau(UUID cycle, String debut, String fin, List<String> jours)
      throws Exception {
    Reponse r =
        post(
            DIRECTEUR_A,
            A,
            "/api/v1/cycles/" + cycle + "/creneaux",
            corps("debut", debut, "fin", fin, "jours", jours));
    assertThat(r.statut()).as(r.corps().toString()).isEqualTo(201);
    return r.id();
  }

  private UUID salle(String nom) throws Exception {
    Reponse r = post(DIRECTEUR_A, A, "/api/v1/salles", corps("nom", nom, "capacite", 40));
    assertThat(r.statut()).as(r.corps().toString()).isEqualTo(201);
    return r.id();
  }

  private UUID classe(String niveau, String nom, UUID salle) throws Exception {
    Map<String, Object> c =
        corps(
            "anneeId",
            annee,
            "niveauId",
            niveau(DIRECTEUR_A, A, niveau),
            "nom",
            nom,
            "capacite",
            40);
    if (salle != null) {
      c.put("salleId", salle);
    }
    Reponse r = post(DIRECTEUR_A, A, "/api/v1/classes", c);
    assertThat(r.statut()).as(r.corps().toString()).isEqualTo(201);
    return r.id();
  }

  protected UUID matiere(String code) throws Exception {
    for (JsonNode m : get(DIRECTEUR_A, A, "/api/v1/matieres").corps()) {
      if (code.equals(m.path("code").asText())) {
        return UUID.fromString(m.path("id").asText());
      }
    }
    throw new AssertionError("Matière introuvable : " + code);
  }

  protected void affecter(String type, UUID qui, UUID classe, UUID matiere) throws Exception {
    Map<String, Object> c =
        corps(
            "type", type,
            "anneeId", annee,
            "utilisateurId", qui,
            "classeId", classe,
            "debut", RENTREE.toString());
    if (matiere != null) {
      c.put("matiereId", matiere);
    }
    Reponse r = post(DIRECTEUR_A, A, "/api/v1/affectations", c);
    assertThat(r.statut()).as(r.corps().toString()).isEqualTo(201);
  }

  /** Affectation de surveillance de l'école A (le rôle SURVEILLANT est ajouté au besoin). */
  protected void surveiller(UUID qui, List<String> cycles, LocalDate debut, LocalDate fin)
      throws Exception {
    Fixtures.appartenance(superUtilisateur(), A, qui, "SURVEILLANT");
    Map<String, Object> c =
        corps(
            "type", "SURVEILLANCE",
            "anneeId", annee,
            "utilisateurId", qui,
            "cycles", cycles,
            "debut", debut.toString());
    if (fin != null) {
      c.put("fin", fin.toString());
    }
    Reponse r = post(DIRECTEUR_A, A, "/api/v1/affectations", c);
    assertThat(r.statut()).as(r.corps().toString()).isEqualTo(201);
  }

  // --- Emploi du temps ---

  protected static Map<String, Object> cours(String jour, UUID creneau, UUID matiere) {
    return corps("jour", jour, "creneauId", creneau, "matiereId", matiere);
  }

  protected static Map<String, Object> cours(
      String jour, UUID creneau, UUID matiere, String groupe, UUID salle) {
    Map<String, Object> c = cours(jour, creneau, matiere);
    if (groupe != null) {
      c.put("groupe", groupe);
    }
    if (salle != null) {
      c.put("salleId", salle);
    }
    return c;
  }

  protected Reponse publier(
      UUID qui, UUID classe, int jeton, LocalDate valableDu, List<Map<String, Object>> cours)
      throws Exception {
    return put(
        qui,
        A,
        "/api/v1/classes/" + classe + "/emploi-du-temps",
        jeton,
        corps("valableDu", valableDu.toString(), "cours", cours));
  }

  protected void publie(
      UUID classe, int jeton, LocalDate valableDu, List<Map<String, Object>> cours)
      throws Exception {
    Reponse r = publier(DIRECTEUR_A, classe, jeton, valableDu, cours);
    assertThat(r.statut()).as(r.corps().toString()).isEqualTo(200);
  }

  /** 6e A le mercredi : maths à 8 h, SVT à 10 h ; le jeudi : maths à 8 h et à 15 h. */
  protected void emploiDuTempsDeLaSixiemeA() throws Exception {
    publie(
        sixiemeA,
        0,
        JOUR,
        List.of(
            cours("WEDNESDAY", m8, maths),
            cours("WEDNESDAY", m10, svt),
            cours("THURSDAY", m8, maths),
            cours("THURSDAY", m15, maths)));
  }

  // --- Séances ---

  protected JsonNode seances(UUID qui, LocalDate date) throws Exception {
    Reponse r = get(qui, A, "/api/v1/seances?date=" + date);
    assertThat(r.statut()).as(r.corps().toString()).isEqualTo(200);
    return r.corps();
  }

  protected List<JsonNode> seancesDe(UUID qui, LocalDate date, UUID classe) throws Exception {
    List<JsonNode> liste = new ArrayList<>();
    for (JsonNode s : seances(qui, date)) {
      if (classe.toString().equals(s.path("classeId").asText())) {
        liste.add(s);
      }
    }
    return liste;
  }

  protected JsonNode seance(LocalDate date, UUID classe, String debut) throws Exception {
    for (JsonNode s : seancesDe(DIRECTEUR_A, date, classe)) {
      if (s.path("debut").asText().startsWith(debut)) {
        return s;
      }
    }
    throw new AssertionError("Séance introuvable : " + classe + " " + date + " " + debut);
  }

  /** Requête avec corps et If-Match (version de la séance lue). */
  protected Reponse envoyer(HttpMethod methode, UUID qui, String url, JsonNode seance, Object corps)
      throws Exception {
    var requete =
        MockMvcRequestBuilders.request(methode, url)
            .header("If-Match", "\"" + seance.path("version").asInt() + "\"");
    if (corps != null) {
      requete.contentType(MediaType.APPLICATION_JSON).content(JSON.writeValueAsString(corps));
    }
    return executer(requete, qui, A);
  }

  protected Reponse annuler(UUID qui, JsonNode seance, Object corps) throws Exception {
    return envoyer(
        HttpMethod.POST,
        qui,
        "/api/v1/seances/" + seance.path("id").asText() + "/annulation",
        seance,
        corps);
  }

  protected int compterSeancesEnBase(LocalDate date) {
    return superUtilisateur()
        .queryForObject(
            "SELECT count(*) FROM ecole.seance WHERE tenant_id = ? AND date = ?"
                + " AND supprime_le IS NULL",
            Integer.class,
            A,
            date);
  }
}
