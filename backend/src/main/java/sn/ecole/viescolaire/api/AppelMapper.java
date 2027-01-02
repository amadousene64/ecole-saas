package sn.ecole.viescolaire.api;

import java.util.List;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import sn.ecole.viescolaire.application.AppelService.Correction;
import sn.ecole.viescolaire.application.AppelService.Ligne;
import sn.ecole.viescolaire.application.AppelService.ResumeAppel;
import sn.ecole.viescolaire.application.AppelService.Saisie;
import sn.ecole.viescolaire.application.AppelService.VueAppel;

@Mapper
interface AppelMapper {

  @Mapping(target = "seanceId", source = "seance.id")
  @Mapping(target = "version", source = "appel.version")
  @Mapping(target = "date", source = "seance.date")
  @Mapping(target = "debut", source = "seance.debut")
  @Mapping(target = "fin", source = "seance.fin")
  @Mapping(target = "classe", source = "seance.classe")
  @Mapping(target = "codeCycle", source = "seance.codeCycle")
  @Mapping(target = "matiere", source = "seance.matiere")
  @Mapping(target = "salle", source = "seance.salle")
  @Mapping(target = "groupe", source = "seance.groupe")
  @Mapping(target = "enseignant", source = "seance.enseignant")
  @Mapping(target = "faitLe", source = "appel.faitLe")
  @Mapping(target = "eleves", source = "lignes")
  AppelDto versDto(VueAppel vue);

  @Mapping(target = "inscriptionId", source = "eleve.inscriptionId")
  @Mapping(target = "matricule", source = "eleve.matricule")
  @Mapping(target = "prenoms", source = "eleve.prenoms")
  @Mapping(target = "nom", source = "eleve.nom")
  @Mapping(target = "photoUrl", source = "eleve.photoUrl")
  @Mapping(target = "statut", source = "pointage.statut")
  @Mapping(target = "heureArrivee", source = "pointage.heureArrivee")
  AppelDto.EleveAppel versDto(Ligne ligne);

  AppelDto.CorrectionAppel versDto(Correction correction);

  ResumeAppelDto versDto(ResumeAppel resume);

  List<ResumeAppelDto> versResumes(List<ResumeAppel> resumes);

  Saisie versSaisie(AppelRequete.PresenceSaisie saisie);

  List<Saisie> versSaisies(List<AppelRequete.PresenceSaisie> saisies);
}
