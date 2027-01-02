package sn.ecole.viescolaire.api;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import sn.ecole.viescolaire.application.AssiduiteService.VueAssiduite;
import sn.ecole.viescolaire.domain.Assiduite.SeancePointee;

@Mapper
interface AssiduiteMapper {

  @Mapping(target = "absences", source = "assiduite.absences")
  @Mapping(target = "minutesAbsence", source = "assiduite.minutesAbsence")
  @Mapping(target = "demiJourneesAbsence", source = "assiduite.demiJourneesAbsence")
  @Mapping(target = "retards", source = "assiduite.retards")
  @Mapping(target = "minutesRetard", source = "assiduite.minutesRetard")
  @Mapping(target = "seances", source = "assiduite.signalees")
  AssiduiteDto versDto(VueAssiduite vue);

  @Mapping(target = "statut", source = "pointage.statut")
  @Mapping(target = "heureArrivee", source = "pointage.heureArrivee")
  AssiduiteDto.SeanceManquee versDto(SeancePointee seance);
}
