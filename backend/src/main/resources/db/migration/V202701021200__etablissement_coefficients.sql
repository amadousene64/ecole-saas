-- Notes (étape A) : coefficients (moyen, secondaire) ou barèmes (élémentaire) des matières, par niveau
-- et par série. Une grille par mode de notation : changer le mode d'un cycle ne réinterprète pas les
-- valeurs déjà saisies.
CREATE TABLE grille_coefficients (
  id             UUID         PRIMARY KEY,
  tenant_id      UUID         NOT NULL REFERENCES tenant(id),
  niveau_id      UUID         NOT NULL,
  serie_id       UUID,
  mode           VARCHAR(11)  NOT NULL,
  modifications  INT          NOT NULL DEFAULT 0,
  cree_le        TIMESTAMPTZ  NOT NULL DEFAULT now(),
  cree_par       UUID,
  modifie_le     TIMESTAMPTZ,
  modifie_par    UUID,
  supprime_le    TIMESTAMPTZ,
  version        INT          NOT NULL DEFAULT 0,
  CONSTRAINT uq_grille_coefficients_id UNIQUE (tenant_id, id),
  CONSTRAINT fk_grille_coefficients_niveau FOREIGN KEY (tenant_id, niveau_id)
    REFERENCES niveau (tenant_id, id),
  CONSTRAINT fk_grille_coefficients_serie FOREIGN KEY (tenant_id, serie_id)
    REFERENCES serie (tenant_id, id),
  CONSTRAINT ck_grille_coefficients_mode CHECK (mode IN ('BAREME', 'COEFFICIENT'))
);
CREATE UNIQUE INDEX uq_grille_coefficients
  ON grille_coefficients (tenant_id, niveau_id, serie_id, mode) NULLS NOT DISTINCT
  WHERE supprime_le IS NULL;

CREATE TABLE coefficient (
  id           UUID           PRIMARY KEY,
  tenant_id    UUID           NOT NULL REFERENCES tenant(id),
  grille_id    UUID           NOT NULL,
  matiere_id   UUID           NOT NULL,
  valeur       NUMERIC(5, 2)  NOT NULL
    CONSTRAINT ck_coefficient_valeur CHECK (valeur > 0 AND valeur <= 500),
  cree_le      TIMESTAMPTZ    NOT NULL DEFAULT now(),
  cree_par     UUID,
  modifie_le   TIMESTAMPTZ,
  modifie_par  UUID,
  supprime_le  TIMESTAMPTZ,
  version      INT            NOT NULL DEFAULT 0,
  CONSTRAINT fk_coefficient_grille FOREIGN KEY (tenant_id, grille_id)
    REFERENCES grille_coefficients (tenant_id, id),
  CONSTRAINT fk_coefficient_matiere FOREIGN KEY (tenant_id, matiere_id)
    REFERENCES matiere (tenant_id, id)
);
CREATE UNIQUE INDEX uq_coefficient_matiere ON coefficient (tenant_id, grille_id, matiere_id)
  WHERE supprime_le IS NULL;

ALTER TABLE grille_coefficients ENABLE ROW LEVEL SECURITY;
ALTER TABLE grille_coefficients FORCE ROW LEVEL SECURITY;
CREATE POLICY isolement_ecole ON grille_coefficients
  USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
  WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

ALTER TABLE coefficient ENABLE ROW LEVEL SECURITY;
ALTER TABLE coefficient FORCE ROW LEVEL SECURITY;
CREATE POLICY isolement_ecole ON coefficient
  USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
  WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

GRANT SELECT, INSERT, UPDATE ON grille_coefficients, coefficient TO ecole_app;
