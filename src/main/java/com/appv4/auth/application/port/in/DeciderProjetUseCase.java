package com.appv4.auth.application.port.in;

/**
 * Arrêt et validation d'un Projet par le parent référent (BACK-88).
 *
 * <p><b>Business :</b> un parent en partage lit seulement. Valider un fini une fois fait monter le badge.
 * <p><b>Technique :</b> {@code POST .../projet/arret} et {@code POST .../projet/{projectId}/validation}.
 * <p><b>Métier / flow :</b> JWT parent → référent → session. Pas d'appel au modèle.
 */
public interface DeciderProjetUseCase {

	MenerProjetUseCase.ProjetVue lire(long userId, String activeRole, long childId);

	MenerProjetUseCase.ProjetVue arreter(long userId, String activeRole, long childId);

	MenerProjetUseCase.ProjetVue valider(long userId, String activeRole, long childId, long projectId);
}
