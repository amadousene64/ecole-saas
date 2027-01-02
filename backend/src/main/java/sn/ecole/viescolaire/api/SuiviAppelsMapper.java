package sn.ecole.viescolaire.api;

import java.util.List;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import sn.ecole.inscription.ContactsEleve.Contact;
import sn.ecole.viescolaire.application.SuiviAppelsService.EleveSignale;
import sn.ecole.viescolaire.application.SuiviAppelsService.LigneAppel;
import sn.ecole.viescolaire.application.SuiviAppelsService.SeanceSignalee;
import sn.ecole.viescolaire.application.SuiviAppelsService.Suivi;

@Mapper
interface SuiviAppelsMapper {

  SuiviAppelsDto versDto(Suivi suivi);

  @Mapping(target = "seanceId", source = "seance.id")
  @Mapping(target = "debut", source = "seance.debut")
  @Mapping(target = "fin", source = "seance.fin")
  @Mapping(target = "classe", source = "seance.classe")
  @Mapping(target = "codeCycle", source = "seance.codeCycle")
  @Mapping(target = "matiere", source = "seance.matiere")
  @Mapping(target = "groupe", source = "seance.groupe")
  @Mapping(target = "enseignant", source = "seance.enseignant")
  SuiviAppelsDto.LigneAppel versDto(LigneAppel ligne);

  @Mapping(target = "inscriptionId", source = "eleve.inscriptionId")
  @Mapping(target = "matricule", source = "eleve.matricule")
  @Mapping(target = "prenoms", source = "eleve.prenoms")
  @Mapping(target = "nom", source = "eleve.nom")
  @Mapping(target = "classe", source = "classe.classe")
  @Mapping(target = "codeCycle", source = "classe.codeCycle")
  SuiviAppelsDto.EleveSignale versDto(EleveSignale eleve);

  @Mapping(target = "seanceId", source = "seance.id")
  @Mapping(target = "debut", source = "seance.debut")
  @Mapping(target = "fin", source = "seance.fin")
  @Mapping(target = "matiere", source = "seance.matiere")
  @Mapping(target = "statut", source = "pointage.statut")
  @Mapping(target = "heureArrivee", source = "pointage.heureArrivee")
  SuiviAppelsDto.SeanceSignalee versDto(SeanceSignalee seance);

  ContactAbsentDto versDto(Contact contact);

  List<ContactAbsentDto> versContacts(List<Contact> contacts);
}
