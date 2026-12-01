-- BACK-85 : le fil du projet ouvert. L'idée, l'étape, et les compteurs.

ALTER TABLE back_child_projects
    ADD COLUMN step VARCHAR(16) NOT NULL DEFAULT 'idee',
    ADD COLUMN idea TEXT NOT NULL DEFAULT '',
    ADD COLUMN understood TEXT NOT NULL DEFAULT '',
    ADD COLUMN question TEXT NOT NULL DEFAULT '',
    ADD COLUMN attendu VARCHAR(16) NOT NULL DEFAULT 'libre',
    ADD COLUMN options TEXT NOT NULL DEFAULT '',
    ADD COLUMN choices TEXT NOT NULL DEFAULT '',
    ADD COLUMN autre BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN last_answer TEXT NOT NULL DEFAULT '',
    ADD COLUMN held_step VARCHAR(16) NOT NULL DEFAULT '',
    ADD COLUMN held_question TEXT NOT NULL DEFAULT '',
    ADD COLUMN held_attendu VARCHAR(16) NOT NULL DEFAULT '',
    ADD COLUMN held_options TEXT NOT NULL DEFAULT '',
    ADD COLUMN held_autre BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN no_progress INTEGER NOT NULL DEFAULT 0,
    ADD COLUMN verif_repeats INTEGER NOT NULL DEFAULT 0,
    ADD COLUMN choix_repeats INTEGER NOT NULL DEFAULT 0;

COMMENT ON COLUMN back_child_projects.step IS
    'Etape du fil : idee, verif, preciser, choix, interet.';
