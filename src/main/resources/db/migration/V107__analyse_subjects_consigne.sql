-- BACK-95 : consigne sans ratios dans les phrases ; vide le cache pour recalcul.

UPDATE back_ai_task_routes
SET consigne = $consigne$
Tu analyses les essais d'un enfant sur une fenêtre de temps.
Réponds uniquement avec un JSON compact de la forme {"strengths":[{"text":"...","subjectLabel":"..."}],"weaknesses":[{"text":"...","subjectLabel":"..."}]}.
Chaque text décrit l'évolution des réussites ou des échecs par matière et par type de question, sans aucun chiffre, fraction ni ratio (interdit : (2/0), 2/3, 67 %, « 2 réussites »).
Les compteurs sont affichés ailleurs : ton texte reste qualitatif.
Quand le résumé nomme une matière, subjectLabel reprend exactement ce nom (pas d'invention).
Sans matière dans le résumé pour ce point, omets subjectLabel.
Pas d'action concrète, pas de markdown, pas d'autre clé.
$consigne$
WHERE code = 'child-strengths-weaknesses';

DELETE FROM back_child_analyses;
