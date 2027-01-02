package sn.ecole.communication.api;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import sn.ecole.communication.application.NotificationService.Journee;
import sn.ecole.communication.application.NotificationService.Ligne;
import sn.ecole.communication.application.ReglageNotificationsService.VueReglage;
import sn.ecole.inscription.ContactsEleve.Correspondants.NomEleve;
import sn.ecole.inscription.ContactsEleve.Correspondants.NomResponsable;

@Mapper
interface NotificationMapper {

  @Mapping(target = "delaiMinutes", expression = "java((int) journee.delai().toMinutes())")
  @Mapping(target = "messages", source = "lignes")
  NotificationsDto versDto(Journee journee);

  @Mapping(target = "id", source = "notification.id")
  @Mapping(target = "type", source = "notification.type")
  @Mapping(target = "matricule", source = "eleve.matricule")
  @Mapping(target = "eleve", source = "eleve")
  @Mapping(target = "responsable", source = "responsable")
  @Mapping(target = "finTelephone", source = "notification.finTelephone")
  @Mapping(target = "texte", source = "notification.texte")
  @Mapping(target = "statut", source = "notification.statut")
  @Mapping(target = "envoyeeLe", source = "notification.envoyeeLe")
  @Mapping(target = "simulee", source = "notification.simulee")
  NotificationsDto.Message versDto(Ligne ligne);

  ReglagesNotificationsDto versDto(VueReglage vue);

  default String nom(NomEleve eleve) {
    return eleve == null ? null : eleve.prenoms() + " " + eleve.nom();
  }

  default String nom(NomResponsable responsable) {
    return responsable == null ? null : responsable.prenoms() + " " + responsable.nom();
  }
}
