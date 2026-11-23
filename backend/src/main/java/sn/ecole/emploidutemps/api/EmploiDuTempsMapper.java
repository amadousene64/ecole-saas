package sn.ecole.emploidutemps.api;

import java.util.List;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import sn.ecole.emploidutemps.application.EmploiDuTempsService.VueCours;
import sn.ecole.emploidutemps.application.EmploiDuTempsService.VueCoursEnseignant;
import sn.ecole.emploidutemps.application.EmploiDuTempsService.VueSemaine;
import sn.ecole.emploidutemps.application.EmploiDuTempsService.VueVersion;
import sn.ecole.emploidutemps.application.SeanceService.VueSeance;
import sn.ecole.emploidutemps.domain.JourNonTravaille;

@Mapper
interface EmploiDuTempsMapper {

  SemaineTypeDto versDto(VueSemaine vue);

  SemaineTypeDto.VersionSemaineType versDto(VueVersion vue);

  SemaineTypeDto.CoursSemaineType versDto(VueCours vue);

  List<CoursEnseignantDto> versCoursEnseignant(List<VueCoursEnseignant> vues);

  CoursEnseignantDto versDto(VueCoursEnseignant vue);

  @Mapping(target = "id", source = "seance.id")
  @Mapping(target = "version", source = "seance.version")
  @Mapping(target = "date", source = "seance.date")
  @Mapping(target = "debut", source = "seance.debut")
  @Mapping(target = "fin", source = "seance.fin")
  @Mapping(target = "classeId", source = "seance.classeId")
  @Mapping(target = "creneauId", source = "seance.creneauId")
  @Mapping(target = "matiereId", source = "seance.matiereId")
  @Mapping(target = "groupe", source = "seance.groupe")
  @Mapping(target = "demiJournee", source = "seance.demiJournee")
  @Mapping(target = "statut", source = "seance.statut")
  @Mapping(target = "remplacantId", source = "seance.remplacantId")
  SeanceDto versDto(VueSeance vue);

  List<SeanceDto> versSeances(List<VueSeance> vues);

  JourNonTravailleDto versDto(JourNonTravaille jour);

  List<JourNonTravailleDto> versJours(List<JourNonTravaille> jours);
}
