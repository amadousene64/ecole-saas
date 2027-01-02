-- Vie scolaire (PR 4, étape A) : appel d'une séance et présence de chaque élève de la classe.

-- Un appel par séance. Classe, date, début, matière et groupe sont recopiés de la séance : ils ne
-- changent pas après la génération, et servent aux totaux et à retrouver le dernier appel du même
-- cours (élèves hors du groupe). cle_idempotence : en-tête Idempotency-Key de la première saisie,
-- qui renvoie le même appel si le téléphone la rejoue.
CREATE TABLE appel (
  id               UUID         PRIMARY KEY,
  tenant_id        UUID         NOT NULL REFERENCES tenant(id),
  seance_id        UUID         NOT NULL,
  annee_id         UUID         NOT NULL,
  classe_id        UUID         NOT NULL,
  date             DATE         NOT NULL,
  debut            TIME         NOT NULL,
  matiere_id       UUID,
  groupe           VARCHAR(30),
  fait_le          TIMESTAMPTZ  NOT NULL,
  fait_par         UUID         NOT NULL,
  cle_idempotence  UUID         NOT NULL,
  corrections      INT          NOT NULL DEFAULT 0
    CONSTRAINT ck_appel_corrections CHECK (corrections >= 0),
  cree_le          TIMESTAMPTZ  NOT NULL DEFAULT now(),
  cree_par         UUID,
  modifie_le       TIMESTAMPTZ,
  modifie_par      UUID,
  supprime_le      TIMESTAMPTZ,
  version          INT          NOT NULL DEFAULT 0,
  CONSTRAINT uq_appel_id UNIQUE (tenant_id, id),
  CONSTRAINT fk_appel_seance FOREIGN KEY (tenant_id, seance_id) REFERENCES seance (tenant_id, id),
  CONSTRAINT fk_appel_annee FOREIGN KEY (tenant_id, annee_id)
    REFERENCES annee_scolaire (tenant_id, id),
  CONSTRAINT fk_appel_classe FOREIGN KEY (tenant_id, classe_id) REFERENCES classe (tenant_id, id),
  CONSTRAINT fk_appel_matiere FOREIGN KEY (tenant_id, matiere_id)
    REFERENCES matiere (tenant_id, id)
);
CREATE UNIQUE INDEX uq_appel_seance ON appel (tenant_id, seance_id) WHERE supprime_le IS NULL;
CREATE INDEX ix_appel_classe_date ON appel (tenant_id, classe_id, date);
CREATE INDEX ix_appel_date ON appel (tenant_id, date);

-- Une ligne par élève de la classe au moment de l'appel, présents compris : la liste ne dépend pas
-- des changements de classe ultérieurs. HORS_GROUPE : élève d'un autre demi-groupe, ni présent ni
-- absent.
CREATE TABLE presence (
  id              UUID         PRIMARY KEY,
  tenant_id       UUID         NOT NULL REFERENCES tenant(id),
  appel_id        UUID         NOT NULL,
  inscription_id  UUID         NOT NULL,
  statut          VARCHAR(11)  NOT NULL,
  heure_arrivee   TIME,
  cree_le         TIMESTAMPTZ  NOT NULL DEFAULT now(),
  cree_par        UUID,
  modifie_le      TIMESTAMPTZ,
  modifie_par     UUID,
  supprime_le     TIMESTAMPTZ,
  version         INT          NOT NULL DEFAULT 0,
  CONSTRAINT uq_presence_id UNIQUE (tenant_id, id),
  CONSTRAINT fk_presence_appel FOREIGN KEY (tenant_id, appel_id) REFERENCES appel (tenant_id, id),
  CONSTRAINT fk_presence_inscription FOREIGN KEY (tenant_id, inscription_id)
    REFERENCES inscription (tenant_id, id),
  CONSTRAINT ck_presence_statut CHECK (statut IN ('PRESENT', 'ABSENT', 'RETARD', 'HORS_GROUPE')),
  CONSTRAINT ck_presence_heure CHECK ((statut = 'RETARD') = (heure_arrivee IS NOT NULL))
);
CREATE UNIQUE INDEX uq_presence_eleve ON presence (tenant_id, appel_id, inscription_id)
  WHERE supprime_le IS NULL;
CREATE INDEX ix_presence_inscription ON presence (tenant_id, inscription_id)
  WHERE statut IN ('ABSENT', 'RETARD') AND supprime_le IS NULL;

ALTER TABLE appel ENABLE ROW LEVEL SECURITY;
ALTER TABLE appel FORCE ROW LEVEL SECURITY;
CREATE POLICY isolement_ecole ON appel
  USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
  WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

ALTER TABLE presence ENABLE ROW LEVEL SECURITY;
ALTER TABLE presence FORCE ROW LEVEL SECURITY;
CREATE POLICY isolement_ecole ON presence
  USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
  WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

GRANT SELECT, INSERT, UPDATE ON appel, presence TO ecole_app;
