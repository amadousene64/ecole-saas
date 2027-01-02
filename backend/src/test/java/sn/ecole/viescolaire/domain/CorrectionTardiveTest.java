package sn.ecole.viescolaire.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import sn.ecole.shared.domain.ErreurMetier;

class CorrectionTardiveTest {

  @Test
  void leMotifEstObligatoireEtCourt() {
    assertThat(CorrectionTardive.motif("  Erreur de saisie ")).isEqualTo("Erreur de saisie");
    assertThatThrownBy(() -> CorrectionTardive.motif(null)).isInstanceOf(ErreurMetier.class);
    assertThatThrownBy(() -> CorrectionTardive.motif("  ")).isInstanceOf(ErreurMetier.class);
    String tropLong = "x".repeat(CorrectionTardive.MOTIF_MAX + 1);
    assertThatThrownBy(() -> CorrectionTardive.motif(tropLong)).isInstanceOf(ErreurMetier.class);
  }
}
