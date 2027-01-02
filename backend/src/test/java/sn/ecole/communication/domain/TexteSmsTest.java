package sn.ecole.communication.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalTime;
import org.junit.jupiter.api.Test;

class TexteSmsTest {

  @Test
  void leMessageDitQuiQuandEtQuiRappeler() {
    assertThat(TexteSms.absence("École Exemple", "Awa", true, LocalTime.of(8, 0), "+221338000000"))
        .isEqualTo("École Exemple : Awa est notée absente ce matin, à 8h. Infos : 33 800 00 00");
    assertThat(TexteSms.absence("École Exemple", "Omar", false, LocalTime.of(15, 5), null))
        .isEqualTo("École Exemple : Omar est noté absent cet après-midi, à 15h05.");
  }

  @Test
  void laCorrectionDitCeQuiEstVrai() {
    LocalTime huit = LocalTime.of(8, 0);
    assertThat(TexteSms.correction("École Exemple", "Awa", true, huit, null, null))
        .isEqualTo("École Exemple : correction, Awa est notée présente ce matin, à 8h.");
    assertThat(TexteSms.correction("École Exemple", "Omar", false, huit, LocalTime.of(8, 40), null))
        .isEqualTo("École Exemple : Omar est arrivé ce matin, à 8h40.");
    assertThat(TexteSms.pasDeCours("École Exemple", "Omar", huit, null))
        .isEqualTo("École Exemple : correction, Omar n'avait pas cours ce matin, à 8h.");
  }

  @Test
  void unCaractereHorsAlphabetGsmPerdSonAccent() {
    assertThat(TexteSms.gsm("Aïssatou Forêt d’Élite")).isEqualTo("Aissatou Foret d'Élite");
    assertThat(TexteSms.gsm("Sacré-Cœur – Ŋoné")).isEqualTo("Sacré-Coeur - Noné");
  }

  @Test
  void leMessageTientToujoursSurUnSms() {
    String texte =
        TexteSms.absence(
            "Groupe scolaire ".repeat(12),
            "Cheikh Ahmadou Bamba ".repeat(5),
            true,
            LocalTime.of(15, 45),
            "+221338000000");
    assertThat(texte.length()).isLessThanOrEqualTo(TexteSms.LONGUEUR_MAX);
    assertThat(texte).endsWith("33 800 00 00");
  }
}
