package com.appv4.ai.application;

/**
 * Consigne de départ du besoin d'Analyse (BACK-39).
 *
 * <p><b>Business :</b> le modèle résume forces et faiblesses sans inventer d'action.
 * <p><b>Technique :</b> texte stocké sur la route ; l'admin peut le remplacer.
 * <p><b>Métier / flow :</b> ensure du besoin → DemanderBesoin préfixe en system.
 */
public final class ConsigneAnalyse {

	public static final String TEXTE = """
			Tu analyses les essais d'un enfant sur une fenêtre de temps.
			Réponds uniquement avec un JSON compact de la forme \
			{"strengths":[{"text":"...","subjectLabel":"..."}],"weaknesses":[{"text":"...","subjectLabel":"..."}]}.
			Chaque text décrit l'évolution des réussites ou des échecs par matière et par type de question.
			Quand le résumé nomme une matière, subjectLabel reprend exactement ce nom (pas d'invention).
			Sans matière dans le résumé pour ce point, omets subjectLabel.
			Pas d'action concrète, pas de markdown, pas d'autre clé.
			""".strip();

	private ConsigneAnalyse() {
	}
}
