package com.appv4.auth.application.port.in;

import java.util.List;

/**
 * Lecture de l'Analyse forces / faiblesses d'un enfant (BACK-39).
 *
 * <p><b>Business :</b> parent ou professeur lit un résumé IA sur une fenêtre d'essais
 * qu'il choisit (7 jours, 30 jours, ou tout l'historique).
 * <p><b>Technique :</b> hors de {@code progress} ; cache par enfant et fenêtre ; besoin
 * {@code child-strengths-weaknesses}.
 * <p><b>Métier / flow :</b> controller parent/teacher → ce port → essais + cache + port besoin.
 */
public interface ReadChildAnalyseUseCase {

	String WINDOW_7 = "7";
	String WINDOW_30 = "30";
	String WINDOW_ALL = "all";

	/**
	 * Lecture parent.
	 *
	 * <p><b>Business :</b> seulement une fiche visible du parent.
	 * <p><b>Technique :</b> {@code window} peut être null → plus courte disponible.
	 * <p><b>Métier / flow :</b> JWT parent → ce port.
	 */
	ChildAnalyseRead readParent(long parentUserId, String activeRole, long childId, String window);

	/**
	 * Lecture professeur.
	 *
	 * <p><b>Business :</b> seulement un élève de sa classe.
	 * <p><b>Technique :</b> mêmes codes de fenêtre que le parent.
	 * <p><b>Métier / flow :</b> JWT teacher → ce port.
	 */
	ChildAnalyseRead readTeacher(long teacherUserId, String activeRole, long childId, String window);

	/**
	 * @param availableWindows fenêtres qui ont au moins un essai, dans l'ordre 7 → 30 → all
	 * @param selectedWindow code retenu, ou null s'il n'y a aucune fenêtre
	 * @param analyse corps, ou null si absente
	 */
	record ChildAnalyseRead(
			List<WindowOption> availableWindows,
			String selectedWindow,
			AnalyseBody analyse) {

		public ChildAnalyseRead {
			availableWindows = availableWindows == null ? List.of() : List.copyOf(availableWindows);
		}
	}

	record WindowOption(String code, String label) {
	}

	/**
	 * @param strengths points forts, jamais null
	 * @param weaknesses points faibles, jamais null
	 */
	record AnalyseBody(List<AnalysePoint> strengths, List<AnalysePoint> weaknesses) {

		public AnalyseBody {
			strengths = strengths == null ? List.of() : List.copyOf(strengths);
			weaknesses = weaknesses == null ? List.of() : List.copyOf(weaknesses);
		}

		public boolean empty() {
			return strengths.isEmpty() && weaknesses.isEmpty();
		}
	}

	/**
	 * @param text phrase affichable
	 * @param subjectLabel matière optionnelle
	 */
	record AnalysePoint(String text, String subjectLabel) {
	}
}
