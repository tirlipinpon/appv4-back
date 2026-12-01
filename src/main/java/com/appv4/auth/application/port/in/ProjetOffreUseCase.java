package com.appv4.auth.application.port.in;

/**
 * Offre d'un Projet pour un enfant (BACK-70).
 *
 * <p><b>Business :</b> à partir de 8 ans, après 7 jours ou si le parent référent autorise.
 * <p><b>Technique :</b> {@code GET /api/ext/projet} et les routes parent du même nom.
 * <p><b>Métier / flow :</b> jeton enfant ou parent → fiche → offre. Pas d'appel au modèle.
 */
public interface ProjetOffreUseCase {

	ProjetLecture lireEnfant(String rawToken);

	ProjetLecture lireParent(long userId, String activeRole, long childId);

	ProjetLecture autoriser(long userId, String activeRole, long childId, boolean allowed);

	/**
	 * Lecture de l'offre. Sous 8 ans, {@code offer} ne sert pas : l'écran ne dessine rien.
	 */
	record ProjetLecture(boolean visible, boolean offer) {
	}
}
