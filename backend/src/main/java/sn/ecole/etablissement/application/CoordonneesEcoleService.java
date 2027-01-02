package sn.ecole.etablissement.application;

import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.ecole.etablissement.CoordonneesEcole;
import sn.ecole.etablissement.domain.EtablissementRepository;

/** Implémentation de {@link CoordonneesEcole}. */
@Service
@Transactional(readOnly = true)
public class CoordonneesEcoleService implements CoordonneesEcole {

  private final EtablissementRepository etablissements;

  public CoordonneesEcoleService(EtablissementRepository etablissements) {
    this.etablissements = etablissements;
  }

  @Override
  public Optional<Coordonnees> coordonnees() {
    return etablissements.findFirstBy().map(e -> new Coordonnees(e.getNom(), e.getTelephone()));
  }
}
