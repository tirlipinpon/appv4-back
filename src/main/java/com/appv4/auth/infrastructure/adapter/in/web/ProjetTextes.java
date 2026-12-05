package com.appv4.auth.infrastructure.adapter.in.web;

/**
 * Mots affichés pour un Projet.
 *
 * <p><b>Business :</b> le parent lit Ouvert, Fini, Lassé ou Arrêté, pas le code stocké.
 * <p><b>Technique :</b> traduit les codes déjà gardés. Un code inconnu reste tel quel.
 * <p><b>Métier / flow :</b> la lecture HTTP ajoute ces libellés. L'écran ne les invente pas.
 */
final class ProjetTextes {

	private ProjetTextes() {
	}

	static String etat(String state) {
		if (state == null) {
			return null;
		}
		return switch (state) {
			case "ouvert" -> "Ouvert";
			case "fini" -> "Fini";
			case "lasse" -> "Lassé";
			case "arrete" -> "Arrêté";
			default -> state;
		};
	}

	static String etape(String step) {
		if (step == null) {
			return null;
		}
		return switch (step) {
			case "idee" -> "Idée";
			case "verif" -> "Vérification";
			case "preciser" -> "Précision";
			case "choix" -> "Choix";
			case "resume" -> "Résumé";
			case "plan" -> "Plan";
			case "image" -> "Image";
			case "interet" -> "Intérêt";
			default -> step;
		};
	}

	static String attendu(String attendu) {
		if (attendu == null) {
			return null;
		}
		return switch (attendu) {
			case "libre" -> "Texte libre";
			case "oui-non" -> "Oui ou non";
			case "choix" -> "Un choix";
			case "terminer-revenir" -> "Terminer ou revenir";
			case "creer-passer" -> "Créer l'image ou passer";
			case "ok" -> "OK";
			default -> attendu;
		};
	}
}
