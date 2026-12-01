-- BACK-89 : la consigne d'un besoin, envoyée au modèle pour l'aider.
-- Vide : l'appel n'ajoute pas de texte. Les tokens ne gardent pas ce texte.

ALTER TABLE back_ai_task_routes
    ADD COLUMN consigne TEXT NOT NULL DEFAULT '';

COMMENT ON COLUMN back_ai_task_routes.consigne IS
    'Texte gardé du besoin, modifiable par l''admin, envoyé au modèle. Vide : pas de texte d''aide.';
