package sn.ecole.personnel.infrastructure;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;
import sn.ecole.personnel.domain.Affectation;
import sn.ecole.personnel.domain.AffectationRepository;

/** Implémentation Spring Data du port {@link AffectationRepository}. */
interface AffectationJpaRepository extends Repository<Affectation, UUID>, AffectationRepository {

  @Override
  @Query(
      """
      select a from Affectation a
      where a.type <> sn.ecole.personnel.domain.TypeAffectation.SURVEILLANCE
        and a.debut <= :jour and (a.fin is null or a.fin > :jour)""")
  List<Affectation> findEnseignementsEnCoursLe(@Param("jour") LocalDate jour);
}
