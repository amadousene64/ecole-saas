-- Vie scolaire (PR 4, étape B) : appel fait ou corrigé par la vie scolaire après la journée. Le motif
-- est obligatoire ; il reste ici, jamais dans le journal d'audit (texte libre).
CREATE TABLE correction_tardive (
  id           UUID          PRIMARY KEY,
  tenant_id    UUID          NOT NULL REFERENCES tenant(id),
  appel_id     UUID          NOT NULL,
  motif        VARCHAR(200)  NOT NULL,
  faite_par    UUID          NOT NULL,
  faite_le     TIMESTAMPTZ   NOT NULL,
  cree_le      TIMESTAMPTZ   NOT NULL DEFAULT now(),
  cree_par     UUID,
  modifie_le   TIMESTAMPTZ,
  modifie_par  UUID,
  supprime_le  TIMESTAMPTZ,
  version      INT           NOT NULL DEFAULT 0,
  CONSTRAINT uq_correction_tardive_id UNIQUE (tenant_id, id),
  CONSTRAINT fk_correction_tardive_appel FOREIGN KEY (tenant_id, appel_id)
    REFERENCES appel (tenant_id, id),
  CONSTRAINT ck_correction_tardive_motif CHECK (btrim(motif) <> '')
);
CREATE INDEX ix_correction_tardive_appel ON correction_tardive (tenant_id, appel_id, faite_le);

ALTER TABLE correction_tardive ENABLE ROW LEVEL SECURITY;
ALTER TABLE correction_tardive FORCE ROW LEVEL SECURITY;
CREATE POLICY isolement_ecole ON correction_tardive
  USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
  WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

-- Une trace ne se modifie pas.
GRANT SELECT, INSERT ON correction_tardive TO ecole_app;
