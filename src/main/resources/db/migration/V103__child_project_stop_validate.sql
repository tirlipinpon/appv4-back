-- BACK-88 : phrase d'arrêt et validation unique d'un Projet fini.

ALTER TABLE back_child_projects
    ADD COLUMN stop_phrase TEXT NOT NULL DEFAULT '',
    ADD COLUMN validated BOOLEAN NOT NULL DEFAULT FALSE;

COMMENT ON COLUMN back_child_projects.stop_phrase IS
    'Phrase figée à l''arrêt : Arrêté par {nom}.';
COMMENT ON COLUMN back_child_projects.validated IS
    'True seulement après une validation du parent référent.';
