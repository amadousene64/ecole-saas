package sn.ecole.etablissement.api;

import java.util.List;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import sn.ecole.etablissement.application.CoefficientService.Grille;
import sn.ecole.etablissement.application.CoefficientService.Ligne;

@Mapper
interface CoefficientMapper {

  @Mapping(target = "niveauId", source = "niveau.id")
  @Mapping(target = "niveau", source = "niveau.libelle")
  @Mapping(target = "serieId", source = "serie.id")
  @Mapping(target = "serie", source = "serie.code")
  GrilleCoefficientsDto versDto(Grille grille);

  List<GrilleCoefficientsDto> versDtos(List<Grille> grilles);

  @Mapping(target = "matiereId", source = "matiere.id")
  @Mapping(target = "code", source = "matiere.code")
  @Mapping(target = "libelle", source = "matiere.libelle")
  @Mapping(target = "groupe", source = "matiere.groupe")
  @Mapping(target = "actif", source = "matiere.actif")
  GrilleCoefficientsDto.LigneCoefficient versDto(Ligne ligne);
}
