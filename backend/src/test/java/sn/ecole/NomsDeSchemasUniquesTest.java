package sn.ecole;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

/**
 * springdoc nomme chaque schéma OpenAPI par le nom simple de sa classe : deux DTO (ou records
 * imbriqués) de même nom dans deux modules se fondraient en un seul schéma, et le client Angular
 * généré casserait l'un des deux écrans sans erreur de compilation côté serveur.
 */
class NomsDeSchemasUniquesTest {

  @Test
  void deuxRecordsDApiNePortentJamaisLeMemeNomSimple() throws Exception {
    Resource[] classes =
        new PathMatchingResourcePatternResolver()
            .getResources("classpath*:sn/ecole/**/api/*.class");
    Map<String, List<String>> parNom = new TreeMap<>();
    for (Resource r : classes) {
      String chemin = r.getURL().toString();
      String nom =
          chemin
              .substring(chemin.indexOf("sn/ecole/"), chemin.length() - ".class".length())
              .replace('/', '.');
      Class<?> classe = Class.forName(nom, false, getClass().getClassLoader());
      if (classe.isRecord() || classe.isEnum()) {
        parNom.computeIfAbsent(classe.getSimpleName(), k -> new ArrayList<>()).add(nom);
      }
    }
    assertThat(parNom).as("records d'API relevés").isNotEmpty();
    assertThat(parNom.entrySet().stream().filter(e -> e.getValue().size() > 1).toList())
        .as("noms de schéma en double")
        .isEmpty();
  }
}
