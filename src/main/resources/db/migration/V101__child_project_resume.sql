-- BACK-86 : le paquet du résumé. L'enfant valide ses choix, puis termine.

ALTER TABLE back_child_projects
    ADD COLUMN pack_idea TEXT NOT NULL DEFAULT '',
    ADD COLUMN pack_choices TEXT NOT NULL DEFAULT '',
    ADD COLUMN pack_resume TEXT NOT NULL DEFAULT '',
    ADD COLUMN pack_image BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN pack_proposition TEXT NOT NULL DEFAULT '',
    ADD COLUMN resume_repeats INTEGER NOT NULL DEFAULT 0;

COMMENT ON COLUMN back_child_projects.step IS
    'Etape du fil : idee, verif, preciser, choix, resume, interet.';
