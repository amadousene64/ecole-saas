-- Emploi du temps (vie scolaire, PR 3) : mode d'appel par cycle, créneau désactivable, semaine type
-- par classe en versions datées (cours avec groupe facultatif), séances datées générées une fois
-- par journée, jours déclarés non travaillés.

-- Mode d'appel : DEMI_JOURNEE (élémentaire : maître titulaire, matin et après-midi) ou SEANCE ;
-- heure de séparation du matin et de l'après-midi, réglable par cycle.
ALTER TABLE cycle ADD COLUMN mode_appel VARCHAR(12) NOT NULL DEFAULT 'SEANCE'
  CONSTRAINT ck_cycle_mode_appel CHECK (mode_appel IN ('DEMI_JOURNEE', 'SEANCE'));
ALTER TABLE cycle ADD COLUMN separation_demi_journee TIME NOT NULL DEFAULT '13:00'
  CONSTRAINT ck_cycle_separation CHECK (separation_demi_journee BETWEEN '10:00' AND '16:00');
-- La RLS forcée cacherait les lignes au propriétaire (aucune école courante) : levée le temps de
-- la reprise, dans la transaction de la migration.
ALTER TABLE cycle NO FORCE ROW LEVEL SECURITY;
UPDATE cycle SET mode_appel = 'DEMI_JOURNEE' WHERE code = 'ELEMENTAIRE';
ALTER TABLE cycle FORCE ROW LEVEL SECURITY;

-- Un créneau qui ne sert plus se désactive : il reste dans les versions et séances existantes.
ALTER TABLE creneau ADD COLUMN actif BOOLEAN NOT NULL DEFAULT TRUE;

-- Version de la semaine type d'une classe : vaut à partir de valable_du, jusqu'à valable_au exclu
-- (nulle : en vigueur jusqu'à nouvel ordre). Une seule version en vigueur à une date.
CREATE TABLE semaine_type (
  id           UUID         PRIMARY KEY,
  tenant_id    UUID         NOT NULL REFERENCES tenant(id),
  annee_id     UUID         NOT NULL,
  classe_id    UUID         NOT NULL,
  valable_du   DATE         NOT NULL,
  valable_au   DATE,
  cree_le      TIMESTAMPTZ  NOT NULL DEFAULT now(),
  cree_par     UUID,
  modifie_le   TIMESTAMPTZ,
  modifie_par  UUID,
  supprime_le  TIMESTAMPTZ,
  version      INT          NOT NULL DEFAULT 0,
  CONSTRAINT uq_semaine_type_id UNIQUE (tenant_id, id),
  CONSTRAINT fk_semaine_type_annee FOREIGN KEY (tenant_id, annee_id)
    REFERENCES annee_scolaire (tenant_id, id),
  CONSTRAINT fk_semaine_type_classe FOREIGN KEY (tenant_id, classe_id)
    REFERENCES classe (tenant_id, id),
  CONSTRAINT ck_semaine_type_periode CHECK (valable_au IS NULL OR valable_au > valable_du)
);
CREATE UNIQUE INDEX uq_semaine_type_classe_debut ON semaine_type (tenant_id, classe_id, valable_du)
  WHERE supprime_le IS NULL;

-- Cours d'une version : un jour (1 = lundi … 7 = dimanche), un créneau, une matière, une salle
-- facultative (sinon celle de la classe), un groupe facultatif (demi-groupe ; nul : toute la
-- classe). Deux groupes différents peuvent partager un créneau, jamais un même groupe.
CREATE TABLE cours_type (
  id               UUID         PRIMARY KEY,
  tenant_id        UUID         NOT NULL REFERENCES tenant(id),
  semaine_type_id  UUID         NOT NULL,
  jour             SMALLINT     NOT NULL CONSTRAINT ck_cours_type_jour CHECK (jour BETWEEN 1 AND 7),
  creneau_id       UUID         NOT NULL,
  matiere_id       UUID         NOT NULL,
  salle_id         UUID,
  groupe           VARCHAR(30),
  cree_le          TIMESTAMPTZ  NOT NULL DEFAULT now(),
  cree_par         UUID,
  modifie_le       TIMESTAMPTZ,
  modifie_par      UUID,
  supprime_le      TIMESTAMPTZ,
  version          INT          NOT NULL DEFAULT 0,
  CONSTRAINT uq_cours_type_id UNIQUE (tenant_id, id),
  CONSTRAINT fk_cours_type_semaine FOREIGN KEY (tenant_id, semaine_type_id)
    REFERENCES semaine_type (tenant_id, id),
  CONSTRAINT fk_cours_type_creneau FOREIGN KEY (tenant_id, creneau_id)
    REFERENCES creneau (tenant_id, id),
  CONSTRAINT fk_cours_type_matiere FOREIGN KEY (tenant_id, matiere_id)
    REFERENCES matiere (tenant_id, id),
  CONSTRAINT fk_cours_type_salle FOREIGN KEY (tenant_id, salle_id) REFERENCES salle (tenant_id, id)
);
CREATE UNIQUE INDEX uq_cours_type_place
  ON cours_type (tenant_id, semaine_type_id, jour, creneau_id, (COALESCE(groupe, '')))
  WHERE supprime_le IS NULL;
CREATE INDEX ix_cours_type_semaine ON cours_type (tenant_id, semaine_type_id);
CREATE INDEX ix_cours_type_creneau ON cours_type (tenant_id, creneau_id);
CREATE INDEX ix_cours_type_matiere ON cours_type (tenant_id, matiere_id);

-- Séance datée d'une classe. Mode « séance » : créneau et matière (salle, groupe facultatifs).
-- Mode « demi-journée » : MATIN ou APRES_MIDI, sans créneau ni matière. L'enseignant n'est pas
-- recopié : il se déduit des affectations à la date (sauf remplaçant désigné).
CREATE TABLE seance (
  id                 UUID          PRIMARY KEY,
  tenant_id          UUID          NOT NULL REFERENCES tenant(id),
  annee_id           UUID          NOT NULL,
  classe_id          UUID          NOT NULL,
  date               DATE          NOT NULL,
  debut              TIME          NOT NULL,
  fin                TIME          NOT NULL,
  creneau_id         UUID,
  matiere_id         UUID,
  salle_id           UUID,
  groupe             VARCHAR(30),
  demi_journee       VARCHAR(10),
  statut             VARCHAR(8)    NOT NULL DEFAULT 'PREVUE',
  cause_annulation   VARCHAR(20),
  motif_annulation   VARCHAR(200),
  remplacant_id      UUID,
  cree_le            TIMESTAMPTZ   NOT NULL DEFAULT now(),
  cree_par           UUID,
  modifie_le         TIMESTAMPTZ,
  modifie_par        UUID,
  supprime_le        TIMESTAMPTZ,
  version            INT           NOT NULL DEFAULT 0,
  CONSTRAINT uq_seance_id UNIQUE (tenant_id, id),
  CONSTRAINT fk_seance_annee FOREIGN KEY (tenant_id, annee_id)
    REFERENCES annee_scolaire (tenant_id, id),
  CONSTRAINT fk_seance_classe FOREIGN KEY (tenant_id, classe_id) REFERENCES classe (tenant_id, id),
  CONSTRAINT fk_seance_creneau FOREIGN KEY (tenant_id, creneau_id)
    REFERENCES creneau (tenant_id, id),
  CONSTRAINT fk_seance_matiere FOREIGN KEY (tenant_id, matiere_id)
    REFERENCES matiere (tenant_id, id),
  CONSTRAINT fk_seance_salle FOREIGN KEY (tenant_id, salle_id) REFERENCES salle (tenant_id, id),
  CONSTRAINT ck_seance_horaire CHECK (fin > debut),
  CONSTRAINT ck_seance_forme CHECK (
    (demi_journee IS NULL AND creneau_id IS NOT NULL AND matiere_id IS NOT NULL)
    OR (demi_journee IN ('MATIN', 'APRES_MIDI') AND creneau_id IS NULL AND matiere_id IS NULL
      AND groupe IS NULL)),
  CONSTRAINT ck_seance_statut CHECK (
    (statut = 'PREVUE' AND cause_annulation IS NULL AND motif_annulation IS NULL)
    OR (statut = 'ANNULEE' AND cause_annulation IN
      ('ABSENCE_ENSEIGNANT', 'AUTRE', 'ANNULATION_GROUPEE', 'JOUR_NON_TRAVAILLE')
      AND motif_annulation IS NOT NULL))
);
-- Une seule séance par classe, date, heure de début et groupe : la génération y insère
-- ON CONFLICT DO NOTHING (deux générations simultanées, une seule séance).
CREATE UNIQUE INDEX uq_seance_place
  ON seance (tenant_id, classe_id, date, debut, (COALESCE(groupe, '')))
  WHERE supprime_le IS NULL;
CREATE INDEX ix_seance_date ON seance (tenant_id, date) WHERE supprime_le IS NULL;
CREATE INDEX ix_seance_remplacant ON seance (tenant_id, remplacant_id, date)
  WHERE remplacant_id IS NOT NULL AND supprime_le IS NULL;
CREATE INDEX ix_seance_creneau ON seance (tenant_id, creneau_id);
CREATE INDEX ix_seance_matiere ON seance (tenant_id, matiere_id);

-- Journée dont les séances ont été générées (une fois par école et par date).
CREATE TABLE journee_seances (
  id           UUID         PRIMARY KEY,
  tenant_id    UUID         NOT NULL REFERENCES tenant(id),
  date         DATE         NOT NULL,
  cree_le      TIMESTAMPTZ  NOT NULL DEFAULT now(),
  cree_par     UUID,
  modifie_le   TIMESTAMPTZ,
  modifie_par  UUID,
  supprime_le  TIMESTAMPTZ,
  version      INT          NOT NULL DEFAULT 0,
  CONSTRAINT uq_journee_seances_date UNIQUE (tenant_id, date)
);

-- Jour déclaré non travaillé (fête décrétée au dernier moment) : toutes ses séances annulées,
-- aucune n'y est plus générée.
CREATE TABLE jour_non_travaille (
  id           UUID          PRIMARY KEY,
  tenant_id    UUID          NOT NULL REFERENCES tenant(id),
  date         DATE          NOT NULL,
  motif        VARCHAR(200)  NOT NULL,
  cree_le      TIMESTAMPTZ   NOT NULL DEFAULT now(),
  cree_par     UUID,
  modifie_le   TIMESTAMPTZ,
  modifie_par  UUID,
  supprime_le  TIMESTAMPTZ,
  version      INT           NOT NULL DEFAULT 0
);
CREATE UNIQUE INDEX uq_jour_non_travaille_date ON jour_non_travaille (tenant_id, date)
  WHERE supprime_le IS NULL;

ALTER TABLE semaine_type ENABLE ROW LEVEL SECURITY;
ALTER TABLE semaine_type FORCE ROW LEVEL SECURITY;
CREATE POLICY isolement_ecole ON semaine_type
  USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
  WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

ALTER TABLE cours_type ENABLE ROW LEVEL SECURITY;
ALTER TABLE cours_type FORCE ROW LEVEL SECURITY;
CREATE POLICY isolement_ecole ON cours_type
  USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
  WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

ALTER TABLE seance ENABLE ROW LEVEL SECURITY;
ALTER TABLE seance FORCE ROW LEVEL SECURITY;
CREATE POLICY isolement_ecole ON seance
  USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
  WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

ALTER TABLE journee_seances ENABLE ROW LEVEL SECURITY;
ALTER TABLE journee_seances FORCE ROW LEVEL SECURITY;
CREATE POLICY isolement_ecole ON journee_seances
  USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
  WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

ALTER TABLE jour_non_travaille ENABLE ROW LEVEL SECURITY;
ALTER TABLE jour_non_travaille FORCE ROW LEVEL SECURITY;
CREATE POLICY isolement_ecole ON jour_non_travaille
  USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
  WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

GRANT SELECT, INSERT, UPDATE
  ON semaine_type, cours_type, seance, journee_seances, jour_non_travaille TO ecole_app;
