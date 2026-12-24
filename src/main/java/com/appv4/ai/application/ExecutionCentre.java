package com.appv4.ai.application;

/**
 * Réponse d'un appel passé par Control Center.
 *
 * <p><b>Business :</b> le texte et les tokens sont ceux renvoyés par l'appel, pas un décompte inventé.
 * <p><b>Technique :</b> {@code modelActual} est le modèle réellement utilisé, secours compris.
 */
public record ExecutionCentre(
		String provider,
		String modelActual,
		String texte,
		Integer tokensInput,
		Integer tokensOutput) {
}
