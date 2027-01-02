package sn.ecole;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import org.junit.jupiter.api.Test;
import sn.ecole.shared.application.AppartenanceService;
import sn.ecole.shared.domain.ContexteTenant;

/** Règles de couches de CLAUDE.md (api → application → domain ← infrastructure). */
class CouchesTests {

  private static final JavaClasses CLASSES =
      new ClassFileImporter()
          .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
          .importPackages("sn.ecole");

  @Test
  void leDomaineNeDependNiDuWebNiDesRepositoriesNiDesAutresCouches() {
    noClasses()
        .that()
        .resideInAPackage("sn.ecole..domain..")
        .should()
        .dependOnClassesThat()
        .resideInAnyPackage(
            "org.springframework.web..",
            "jakarta.servlet..",
            "org.springframework.data.repository..",
            "org.springframework.data.jpa.repository..",
            "sn.ecole..application..",
            "sn.ecole..api..",
            "sn.ecole..infrastructure..")
        .check(CLASSES);
  }

  @Test
  void lApplicationNeDependNiDeLApiNiDeLInfrastructure() {
    noClasses()
        .that()
        .resideInAPackage("sn.ecole..application..")
        .should()
        .dependOnClassesThat()
        .resideInAnyPackage("sn.ecole..api..", "sn.ecole..infrastructure..")
        .check(CLASSES);
  }

  @Test
  void lInfrastructureNeDependPasDeLApi() {
    noClasses()
        .that()
        .resideInAPackage("sn.ecole..infrastructure..")
        .should()
        .dependOnClassesThat()
        .resideInAPackage("sn.ecole..api..")
        .check(CLASSES);
  }

  /**
   * Le rattachement d'un compte comme parent ou élève sans directeur n'est permis qu'après
   * vérification d'un code d'activation : un seul appelant possible.
   */
  @Test
  void seuleLActivationParCodeRattacheUnCompteSansDirecteur() {
    noClasses()
        .that()
        .doNotHaveFullyQualifiedName("sn.ecole.inscription.application.ActivationService")
        .should()
        .callMethodWhere(
            DescribedPredicate.describe(
                "AppartenanceService.rattacherParActivation",
                appel ->
                    appel.getTarget().getOwner().isEquivalentTo(AppartenanceService.class)
                        && appel.getTarget().getName().equals("rattacherParActivation")))
        .check(CLASSES);
  }

  /**
   * Séances, élèves et contacts lus pour l'appel : ces ports ne contrôlent pas le périmètre,
   * l'appel le fait. Aucun autre module ne s'en sert.
   */
  @Test
  void seulLAppelLitLesPortsSansControleDePerimetre() {
    noClasses()
        .that()
        .resideOutsideOfPackages("sn.ecole.viescolaire..", "sn.ecole.inscription..")
        .should()
        .dependOnClassesThat()
        .haveNameMatching("sn\\.ecole\\.inscription\\.ElevesDeClasse.*")
        .check(CLASSES);
    noClasses()
        .that()
        .resideOutsideOfPackages("sn.ecole.viescolaire..", "sn.ecole.emploidutemps..")
        .should()
        .dependOnClassesThat()
        .haveNameMatching("sn\\.ecole\\.emploidutemps\\.SeancesScolaires.*")
        .check(CLASSES);
    noClasses()
        .that()
        .resideOutsideOfPackages("sn.ecole.viescolaire..", "sn.ecole.inscription..")
        .should()
        .callMethodWhere(
            DescribedPredicate.describe(
                "ContactsEleve.aJoindre", appel -> appel.getTarget().getName().equals("aJoindre")))
        .check(CLASSES);
  }

  @Test
  void seulsLeFiltreHttpEtExecutionPourTenantOuvrentUnContexteDEcole() {
    noClasses()
        .that()
        .doNotHaveFullyQualifiedName("sn.ecole.shared.api.FiltreTenant")
        .and()
        .doNotHaveFullyQualifiedName("sn.ecole.shared.application.ExecutionPourTenant")
        .should()
        .callMethodWhere(
            DescribedPredicate.describe(
                "ContexteTenant.executer",
                appel ->
                    appel.getTarget().getOwner().isEquivalentTo(ContexteTenant.class)
                        && appel.getTarget().getName().equals("executer")))
        .check(CLASSES);
  }

  /** Lectures sans utilisateur connecté : par les tâches de fond de la communication seulement. */
  @Test
  void aucunControleurNeLitLesPortsDesTachesDeFond() {
    noClasses()
        .that()
        .resideOutsideOfPackages("sn.ecole.communication.application..", "sn.ecole.viescolaire..")
        .should()
        .dependOnClassesThat()
        .haveNameMatching("sn\\.ecole\\.viescolaire\\.AbsencesSignalees.*")
        .check(CLASSES);
    noClasses()
        .that()
        .resideOutsideOfPackages(
            "sn.ecole.communication.application..", "sn.ecole.inscription.application..")
        .should()
        .callMethodWhere(
            DescribedPredicate.describe(
                "ContactsEleve.pourNotification ou destinatairesNotifications",
                appel ->
                    appel.getTarget().getName().equals("pourNotification")
                        || appel.getTarget().getName().equals("destinatairesNotifications")))
        .check(CLASSES);
  }
}
