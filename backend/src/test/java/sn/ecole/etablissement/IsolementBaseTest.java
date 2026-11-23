package sn.ecole.etablissement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static sn.ecole.Fixtures.DIRECTEUR_A;
import static sn.ecole.Fixtures.DIRECTEUR_B;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Isolement des écoles au niveau de PostgreSQL, avec le rôle applicatif (soumis à la RLS) : même
 * une requête fautive de l'application ne peut ni lire ni écrire chez une autre école.
 */
class IsolementBaseTest extends TestEtablissement {

  private static final List<String> TABLES =
      List.of(
          "etablissement",
          "etablissement_image",
          "cycle",
          "niveau",
          "serie",
          "niveau_serie",
          "annee_scolaire",
          "periode",
          "evenement_calendrier",
          "salle",
          "classe",
          "parametres_cycle_annee",
          "parametres_niveau_annee",
          "matiere",
          "creneau",
          "affectation",
          "membre_personnel",
          "semaine_type",
          "cours_type",
          "seance",
          "journee_seances",
          "jour_non_travaille");

  private UUID anneeA;
  private UUID anneeB;
  private UUID classeA;
  private UUID niveauA;

  @BeforeEach
  void donnees() throws Exception {
    anneeA = creerEtOuvrirAnnee(DIRECTEUR_A, A);
    anneeB = creerEtOuvrirAnnee(DIRECTEUR_B, B);
    niveauA = niveau(DIRECTEUR_A, A, "TLE");
    classeA =
        post(
                DIRECTEUR_A,
                A,
                "/api/v1/classes",
                corps(
                    "anneeId",
                    anneeA,
                    "niveauId",
                    niveauA,
                    "serieId",
                    serie(DIRECTEUR_A, A, "S2"),
                    "nom",
                    "TS2B",
                    "capacite",
                    40))
            .id();
    post(
        DIRECTEUR_B,
        B,
        "/api/v1/classes",
        corps(
            "anneeId",
            anneeB,
            "niveauId",
            niveau(DIRECTEUR_B, B, "CP"),
            "nom",
            "CPA",
            "capacite",
            30));
    post(DIRECTEUR_A, A, "/api/v1/salles", corps("nom", "Salle A", "capacite", 40));
    post(DIRECTEUR_B, B, "/api/v1/salles", corps("nom", "Salle B", "capacite", 40));
    for (var ecole : java.util.Map.of(A, DIRECTEUR_A, B, DIRECTEUR_B).entrySet()) {
      String cycle =
          get(ecole.getValue(), ecole.getKey(), "/api/v1/cycles")
              .corps()
              .get(0)
              .path("id")
              .asText();
      post(
          ecole.getValue(),
          ecole.getKey(),
          "/api/v1/cycles/" + cycle + "/creneaux",
          corps("debut", "08:00", "fin", "10:00", "jours", List.of("MONDAY")));
    }
    surveillerToutesLesClasses(sn.ecole.Fixtures.SURVEILLANT_A, A, DIRECTEUR_A, anneeA);
    surveillerToutesLesClasses(sn.ecole.Fixtures.SURVEILLANT_B, B, DIRECTEUR_B, anneeB);
    for (var membre :
        java.util.Map.of(A, sn.ecole.Fixtures.SURVEILLANT_A, B, sn.ecole.Fixtures.SURVEILLANT_B)
            .entrySet()) {
      superUtilisateur()
          .update(
              "INSERT INTO ecole.membre_personnel (id, tenant_id, utilisateur_id, vu_le)"
                  + " VALUES (gen_random_uuid(), ?, ?, now())",
              membre.getKey(),
              membre.getValue());
    }
    // Emploi du temps : une version, un cours, une séance, une journée générée, un jour chômé.
    for (UUID ecole : List.of(A, B)) {
      superUtilisateur()
          .update(
              """
              WITH c AS (SELECT id, annee_id FROM ecole.classe WHERE tenant_id = ? LIMIT 1),
                   cr AS (SELECT id FROM ecole.creneau WHERE tenant_id = ? LIMIT 1),
                   m AS (SELECT id FROM ecole.matiere WHERE tenant_id = ? LIMIT 1),
                   s AS (INSERT INTO ecole.semaine_type (id, tenant_id, annee_id, classe_id, valable_du)
                         SELECT gen_random_uuid(), ?, c.annee_id, c.id, DATE '2026-10-05' FROM c
                         RETURNING id),
                   ct AS (INSERT INTO ecole.cours_type
                            (id, tenant_id, semaine_type_id, jour, creneau_id, matiere_id)
                          SELECT gen_random_uuid(), ?, s.id, 1, cr.id, m.id FROM s, cr, m)
              INSERT INTO ecole.seance (id, tenant_id, annee_id, classe_id, date, debut, fin,
                                        creneau_id, matiere_id)
              SELECT gen_random_uuid(), ?, c.annee_id, c.id, DATE '2026-11-02', TIME '08:00',
                     TIME '10:00', cr.id, m.id
              FROM c, cr, m""",
              ecole,
              ecole,
              ecole,
              ecole,
              ecole,
              ecole);
      superUtilisateur()
          .update(
              "INSERT INTO ecole.journee_seances (id, tenant_id, date)"
                  + " VALUES (gen_random_uuid(), ?, DATE '2026-11-02')",
              ecole);
      superUtilisateur()
          .update(
              "INSERT INTO ecole.jour_non_travaille (id, tenant_id, date, motif)"
                  + " VALUES (gen_random_uuid(), ?, DATE '2026-11-03', 'Fête')",
              ecole);
    }
    televerser(DIRECTEUR_A, A, "LOGO", png(32, 32), "a.png");
    televerser(DIRECTEUR_B, B, "LOGO", png(32, 32), "b.png");
  }

  /**
   * Exécute {@code action} sur une connexion du rôle applicatif placée dans l'école {@code ecole}.
   */
  private static <T> T dansEcole(UUID ecole, ConnectionCallback<T> action) {
    JdbcTemplate jdbc = roleApplicatif();
    return jdbc.execute(
        (ConnectionCallback<T>)
            connexion -> {
              try (PreparedStatement ps =
                  connexion.prepareStatement("SELECT set_config('app.tenant_id', ?, false)")) {
                ps.setString(1, ecole == null ? "" : ecole.toString());
                ps.execute();
              }
              return action.doInConnection(connexion);
            });
  }

  private static int compter(UUID ecole, String sql) {
    return dansEcole(
        ecole,
        connexion -> {
          try (PreparedStatement ps = connexion.prepareStatement(sql);
              ResultSet rs = ps.executeQuery()) {
            rs.next();
            return rs.getInt(1);
          }
        });
  }

  private static int modifier(UUID ecole, String sql, Object... parametres) {
    return dansEcole(
        ecole,
        connexion -> {
          try (PreparedStatement ps = connexion.prepareStatement(sql)) {
            for (int i = 0; i < parametres.length; i++) {
              ps.setObject(i + 1, parametres[i]);
            }
            return ps.executeUpdate();
          }
        });
  }

  @Test
  void chaqueEcoleNeVoitQueSesLignesDansChaqueTable() {
    for (String table : TABLES) {
      int total =
          superUtilisateur().queryForObject("SELECT count(*) FROM ecole." + table, Integer.class);
      int chezA = compter(A, "SELECT count(*) FROM " + table);
      int chezB = compter(B, "SELECT count(*) FROM " + table);
      assertThat(chezA).as("lignes de %s visibles par A", table).isPositive();
      assertThat(chezB).as("lignes de %s visibles par B", table).isPositive();
      assertThat(chezA + chezB).as("A + B = tout pour %s", table).isEqualTo(total);
      assertThat(compter(A, "SELECT count(*) FROM " + table + " WHERE tenant_id <> '" + A + "'"))
          .as("lignes étrangères vues par A dans %s", table)
          .isZero();
    }
  }

  @Test
  void sansEcoleSelectionneeAucuneLigneNEstVisible() {
    for (String table : TABLES) {
      assertThat(compter(null, "SELECT count(*) FROM " + table)).as(table).isZero();
    }
  }

  @Test
  void uneEcoleNeModifieNiNeSupprimeLesLignesDUneAutre() {
    assertThat(modifier(B, "UPDATE classe SET nom = 'HACK' WHERE id = ?", classeA)).isZero();
    assertThat(modifier(B, "UPDATE annee_scolaire SET libelle = '2000-2001' WHERE id = ?", anneeA))
        .isZero();
    assertThat(modifier(B, "UPDATE etablissement SET nom = 'HACK' WHERE tenant_id = ?", A))
        .isZero();
    assertThat(modifier(B, "UPDATE niveau SET libelle = 'HACK' WHERE id = ?", niveauA)).isZero();
    assertThat(modifier(B, "UPDATE periode SET libelle = 'HACK' WHERE annee_id = ?", anneeA))
        .isZero();
    // Le rôle applicatif n'a de toute façon pas le droit DELETE.
    assertThatThrownBy(() -> modifier(A, "DELETE FROM classe WHERE id = ?", classeA))
        .isInstanceOf(DataAccessException.class);

    assertThat(
            superUtilisateur()
                .queryForObject("SELECT nom FROM ecole.classe WHERE id = ?", String.class, classeA))
        .isEqualTo("TS2B");
  }

  @Test
  void uneEcoleNePeutPasEcrireUneLigneAuNomDUneAutre() {
    assertThatThrownBy(
            () ->
                modifier(
                    B,
                    "INSERT INTO salle (id, tenant_id, nom, capacite) VALUES (gen_random_uuid(), ?, 'Intruse', 10)",
                    A))
        .isInstanceOf(DataAccessException.class)
        .rootCause()
        .hasMessageContaining("row-level security");
  }

  @Test
  void uneClasseNePeutPasReferencerLeNiveauLAnneeOuLaSalleDUneAutreEcole() {
    UUID anneeDeB = anneeB;
    // Niveau de A, année de B, contexte B : la clé étrangère composite (tenant_id, id) refuse.
    assertThatThrownBy(
            () ->
                modifier(
                    B,
                    "INSERT INTO classe (id, tenant_id, annee_id, niveau_id, nom, capacite)"
                        + " VALUES (gen_random_uuid(), ?, ?, ?, 'CROISEE', 30)",
                    B,
                    anneeDeB,
                    niveauA))
        .isInstanceOf(DataAccessException.class)
        .hasMessageContaining("fk_classe_niveau");

    UUID niveauB =
        superUtilisateur()
            .queryForObject(
                "SELECT id FROM ecole.niveau WHERE tenant_id = ? AND code = 'CP'", UUID.class, B);
    assertThatThrownBy(
            () ->
                modifier(
                    B,
                    "INSERT INTO classe (id, tenant_id, annee_id, niveau_id, nom, capacite)"
                        + " VALUES (gen_random_uuid(), ?, ?, ?, 'CROISEE', 30)",
                    B,
                    anneeA,
                    niveauB))
        .isInstanceOf(DataAccessException.class)
        .hasMessageContaining("fk_classe_annee");

    UUID salleA =
        superUtilisateur()
            .queryForObject("SELECT id FROM ecole.salle WHERE tenant_id = ?", UUID.class, A);
    assertThatThrownBy(
            () ->
                modifier(
                    B,
                    "INSERT INTO classe (id, tenant_id, annee_id, niveau_id, nom, capacite, salle_id)"
                        + " VALUES (gen_random_uuid(), ?, ?, ?, 'CROISEE', 30, ?)",
                    B,
                    anneeDeB,
                    niveauB,
                    salleA))
        .isInstanceOf(DataAccessException.class)
        .hasMessageContaining("fk_classe_salle");
  }

  @Test
  void lesPeriodesEtLesSeriesNeSeMelangentPasEntreEcoles() {
    UUID cycleA =
        superUtilisateur()
            .queryForObject(
                "SELECT id FROM ecole.cycle WHERE tenant_id = ? LIMIT 1", UUID.class, A);
    assertThatThrownBy(
            () ->
                modifier(
                    B,
                    "INSERT INTO periode (id, tenant_id, annee_id, cycle_id, numero, libelle, date_debut, date_fin)"
                        + " VALUES (gen_random_uuid(), ?, ?, ?, 4, 'Croisée', '2026-10-05', '2026-12-01')",
                    B,
                    anneeB,
                    cycleA))
        .isInstanceOf(DataAccessException.class)
        .hasMessageContaining("fk_periode_cycle");

    UUID serieA =
        superUtilisateur()
            .queryForObject(
                "SELECT id FROM ecole.serie WHERE tenant_id = ? LIMIT 1", UUID.class, A);
    UUID niveauB =
        superUtilisateur()
            .queryForObject(
                "SELECT id FROM ecole.niveau WHERE tenant_id = ? LIMIT 1", UUID.class, B);
    assertThatThrownBy(
            () ->
                modifier(
                    B,
                    "INSERT INTO niveau_serie (id, tenant_id, niveau_id, serie_id) VALUES (gen_random_uuid(), ?, ?, ?)",
                    B,
                    niveauB,
                    serieA))
        .isInstanceOf(DataAccessException.class)
        .hasMessageContaining("fk_niveau_serie_serie");
  }
}
