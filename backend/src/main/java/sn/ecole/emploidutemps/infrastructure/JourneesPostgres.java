package sn.ecole.emploidutemps.infrastructure;

import jakarta.persistence.EntityManager;
import java.sql.Date;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import sn.ecole.emploidutemps.domain.Journees;
import sn.ecole.emploidutemps.domain.Seance;
import sn.ecole.shared.domain.ContexteTenant;
import sn.ecole.shared.domain.Identifiants;

/**
 * Génération concurrente sans doublon : {@code INSERT … ON CONFLICT DO NOTHING} sur la marque de la
 * journée (unique par école et date) et sur la place de chaque séance (unique par classe, date,
 * début et groupe). Une seconde transaction qui marque la même journée attend la première, puis ne
 * génère rien. Filtre tenant explicite (et RLS).
 */
@Component
class JourneesPostgres implements Journees {

  private final EntityManager em;

  JourneesPostgres(EntityManager em) {
    this.em = em;
  }

  @Override
  @Transactional(propagation = Propagation.MANDATORY)
  public boolean marquer(LocalDate date) {
    int inseree =
        em.createNativeQuery(
                """
                INSERT INTO journee_seances (id, tenant_id, date)
                VALUES (:id, :tenant, :date)
                ON CONFLICT (tenant_id, date) DO NOTHING""")
            .setParameter("id", Identifiants.uuidV7())
            .setParameter("tenant", ContexteTenant.exiger())
            .setParameter("date", Objects.requireNonNull(date))
            .executeUpdate();
    return inseree == 1;
  }

  @Override
  @Transactional(propagation = Propagation.MANDATORY)
  public boolean estGeneree(LocalDate date) {
    return !em.createNativeQuery(
            "SELECT 1 FROM journee_seances WHERE tenant_id = :tenant AND date = :date")
        .setParameter("tenant", ContexteTenant.exiger())
        .setParameter("date", date)
        .getResultList()
        .isEmpty();
  }

  @Override
  @Transactional(propagation = Propagation.MANDATORY)
  public void verrouillerGeneration() {
    em.createNativeQuery(
            "SELECT 1 FROM (SELECT pg_advisory_xact_lock(hashtextextended(:cle, 0))) verrou")
        .setParameter("cle", "emploidutemps:" + ContexteTenant.exiger() + ":generation")
        .getSingleResult();
  }

  @Override
  @Transactional(propagation = Propagation.MANDATORY)
  public List<LocalDate> genereesDepuis(LocalDate date) {
    List<?> lignes =
        em.createNativeQuery(
                """
                SELECT date FROM journee_seances
                WHERE tenant_id = :tenant AND date >= :date AND supprime_le IS NULL
                ORDER BY date""")
            .setParameter("tenant", ContexteTenant.exiger())
            .setParameter("date", date)
            .getResultList();
    return lignes.stream().map(l -> l instanceof Date d ? d.toLocalDate() : (LocalDate) l).toList();
  }

  @Override
  @Transactional(propagation = Propagation.MANDATORY)
  public void inserer(Seance s, UUID auteur) {
    // Valeurs facultatives passées en texte puis converties : un null reste typé.
    em.createNativeQuery(
            """
            INSERT INTO seance (id, tenant_id, annee_id, classe_id, date, debut, fin, creneau_id,
                                matiere_id, salle_id, groupe, demi_journee, statut, cree_par)
            VALUES (:id, :tenant, :annee, :classe, :date, CAST(:debut AS time),
                    CAST(:fin AS time), CAST(:creneau AS uuid), CAST(:matiere AS uuid),
                    CAST(:salle AS uuid), CAST(:groupe AS varchar), CAST(:demi AS varchar),
                    'PREVUE', CAST(:auteur AS uuid))
            ON CONFLICT (tenant_id, classe_id, date, debut, (COALESCE(groupe, '')))
              WHERE supprime_le IS NULL
            DO NOTHING""")
        .setParameter("id", s.getId())
        .setParameter("tenant", ContexteTenant.exiger())
        .setParameter("annee", s.getAnneeId())
        .setParameter("classe", s.getClasseId())
        .setParameter("date", s.getDate())
        .setParameter("debut", s.getDebut().toString())
        .setParameter("fin", s.getFin().toString())
        .setParameter("creneau", Objects.toString(s.getCreneauId(), null))
        .setParameter("matiere", Objects.toString(s.getMatiereId(), null))
        .setParameter("salle", Objects.toString(s.getSalleId(), null))
        .setParameter("groupe", s.getGroupe())
        .setParameter("demi", s.getDemiJournee() == null ? null : s.getDemiJournee().name())
        .setParameter("auteur", Objects.toString(auteur, null))
        .executeUpdate();
  }

  @Override
  @Transactional(propagation = Propagation.MANDATORY)
  public void verrouillerClasse(UUID classeId) {
    em.createNativeQuery(
            "SELECT 1 FROM (SELECT pg_advisory_xact_lock(hashtextextended(:cle, 0))) verrou")
        .setParameter("cle", "emploidutemps:" + ContexteTenant.exiger() + ":classe:" + classeId)
        .getSingleResult();
  }
}
