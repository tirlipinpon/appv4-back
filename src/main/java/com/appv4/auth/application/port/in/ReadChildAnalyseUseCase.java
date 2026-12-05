package com.appv4.auth.application.port.in;

import java.util.List;

/**
 * Lecture de l'Analyse forces / faiblesses d'un enfant (BACK-39, BACK-95).
 *
 * <p><b>Business :</b> parent ou professeur lit un résumé par matière sur une fenêtre d'essais
 * qu'il choisit (7 jours, 30 jours, ou tout l'historique).
 * <p><b>Technique :</b> hors de {@code progress} ; stats calculées sur les essais ; phrases IA en cache.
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
	 * @param subjects matières de la fenêtre, jamais null ; stats issues des essais
	 */
	record AnalyseBody(List<AnalyseSubject> subjects) {

		public AnalyseBody {
			subjects = subjects == null ? List.of() : List.copyOf(subjects);
		}

		public boolean empty() {
			return subjects.isEmpty();
		}
	}

	/**
	 * @param subjectLabel nom de la matière
	 * @param successPercent pourcentage entier de réussites sur la matière
	 * @param passedCount réussites sur la matière
	 * @param failedCount échecs sur la matière
	 * @param forms compteurs par forme de question
	 * @param strengths phrases IA (sans ratio)
	 * @param weaknesses phrases IA (sans ratio)
	 */
	record AnalyseSubject(
			String subjectLabel,
			int successPercent,
			int passedCount,
			int failedCount,
			List<AnalyseFormStat> forms,
			List<AnalysePhrase> strengths,
			List<AnalysePhrase> weaknesses) {

		public AnalyseSubject {
			forms = forms == null ? List.of() : List.copyOf(forms);
			strengths = strengths == null ? List.of() : List.copyOf(strengths);
			weaknesses = weaknesses == null ? List.of() : List.copyOf(weaknesses);
		}
	}

	/**
	 * @param formLabel libellé métier de la forme
	 * @param passedCount réussites
	 * @param failedCount échecs
	 */
	record AnalyseFormStat(String formLabel, int passedCount, int failedCount) {
	}

	/** @param text phrase affichable sans ratio numérique ambigu */
	record AnalysePhrase(String text) {
	}
}
