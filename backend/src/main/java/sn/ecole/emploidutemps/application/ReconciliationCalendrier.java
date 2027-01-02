package sn.ecole.emploidutemps.application;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import sn.ecole.emploidutemps.SeancesAnnulees;
import sn.ecole.emploidutemps.domain.Journees;
import sn.ecole.emploidutemps.domain.Seance;
import sn.ecole.emploidutemps.domain.SeanceRepository;
import sn.ecole.etablissement.CalendrierModifie;
import sn.ecole.etablissement.ReferentielScolaire.AnneeEnCours;
import sn.ecole.shared.application.JournalAudit;
import sn.ecole.shared.domain.ContexteTenant;

/**
 * Férié ou vacances ajoutés, modifiés ou retirés : sur les journées déjà générées, à partir
 * d'aujourd'hui, les séances d'un jour devenu chômé sont retirées et celles d'un jour redevenu
 * ouvré sont générées. Dans la transaction de la modification du calendrier ; le passé ne change
 * pas.
 */
@Component
class ReconciliationCalendrier {

  private final Journees journees;
  private final SeanceRepository seances;
  private final GenerateurSeances generateur;
  private final JournalAudit journal;
  private final ApplicationEventPublisher publication;
  private final Clock horloge;

  ReconciliationCalendrier(
      Journees journees,
      SeanceRepository seances,
      GenerateurSeances generateur,
      JournalAudit journal,
      ApplicationEventPublisher publication,
      Clock horloge) {
    this.journees = journees;
    this.seances = seances;
    this.generateur = generateur;
    this.journal = journal;
    this.publication = publication;
    this.horloge = horloge;
  }

  @EventListener
  @Transactional(propagation = Propagation.MANDATORY)
  void calendrierModifie(CalendrierModifie e) {
    LocalDate aujourdhui = generateur.aujourdhui();
    LocalDate depuis = e.debut().isBefore(aujourdhui) ? aujourdhui : e.debut();
    if (depuis.isAfter(e.fin())) {
      return;
    }
    Optional<AnneeEnCours> annee = generateur.anneeDe(depuis);
    if (annee.isEmpty() || !annee.get().id().equals(e.anneeId())) {
      return;
    }
    journees.verrouillerGeneration();
    int retirees = 0;
    for (LocalDate d : journees.genereesDepuis(depuis)) {
      if (d.isAfter(e.fin())) {
        break;
      }
      if (generateur.estChome(annee.get().id(), d)) {
        List<Seance> duJour = seances.findByDateOrderByDebutAsc(d);
        // Celles déjà annulées ont été publiées à leur annulation.
        List<UUID> prevues = duJour.stream().filter(Seance::estPrevue).map(Seance::getId).toList();
        for (Seance s : duJour) {
          s.retirer(horloge.instant());
          seances.save(s);
          retirees++;
        }
        if (!prevues.isEmpty()) {
          // Comme un jour déclaré non travaillé : un appel déjà fait ne compte plus.
          publication.publishEvent(new SeancesAnnulees(d, prevues, true));
        }
      } else {
        generateur.generer(annee.get(), d, null);
      }
    }
    if (retirees > 0) {
      journal.consigner(
          "SEANCES_RETIREES",
          "Tenant",
          ContexteTenant.exiger(),
          Map.of(
              "motif",
              "CALENDRIER",
              "debut",
              depuis.toString(),
              "fin",
              e.fin().toString(),
              "nombre",
              retirees));
    }
  }
}
