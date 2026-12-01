package com.appv4.auth.application.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Enveloppe renvoyée par le guide (BACK-85).
 *
 * <p><b>Business :</b> l'API ne devine pas la marque en lisant la phrase de l'enfant.
 * <p><b>Technique :</b> lignes TEXTE, MARQUE, ATTENDU, CHOIX, AUTRE.
 */
final class EnveloppeProjet {

	record Lu(String texte, String marque, String attendu, List<String> choix, boolean autre) {
	}

	record Paquet(String idee, List<String> choix, String resume, boolean image, String proposition) {
	}

	record ImageLu(String refus, String imageBase64) {
	}

	private EnveloppeProjet() {
	}

	/**
	 * Réponse de {@code project-image}. Un seul des deux blocs, sinon échec.
	 */
	static Optional<ImageLu> image(String brut) {
		if (brut == null || brut.isBlank()) {
			return Optional.empty();
		}
		String refus = null;
		String image = null;
		StringBuilder imageSuite = null;
		for (String line : brut.split("\\R", -1)) {
			if (line.startsWith("REFUS:")) {
				refus = line.substring("REFUS:".length()).trim();
				imageSuite = null;
			} else if (line.startsWith("IMAGE:")) {
				image = line.substring("IMAGE:".length()).trim();
				imageSuite = new StringBuilder(image);
			} else if (imageSuite != null) {
				imageSuite.append(line.trim());
			}
		}
		if (imageSuite != null) {
			image = imageSuite.toString();
		}
		boolean hasRefus = refus != null && !refus.isEmpty();
		boolean hasImage = image != null && !image.isEmpty();
		if (hasRefus == hasImage) {
			return Optional.empty();
		}
		return Optional.of(new ImageLu(hasRefus ? refus : null, hasImage ? image : null));
	}

	static Optional<Paquet> paquet(String brut) {
		if (brut == null || brut.isBlank()) {
			return Optional.empty();
		}
		String idee = null;
		String choix = null;
		String resume = null;
		String image = null;
		String proposition = null;
		for (String line : brut.split("\\R")) {
			if (line.startsWith("IDEE:")) {
				idee = line.substring("IDEE:".length()).trim();
			} else if (line.startsWith("CHOIX:")) {
				choix = line.substring("CHOIX:".length()).trim();
			} else if (line.startsWith("RESUME:")) {
				resume = line.substring("RESUME:".length()).trim();
			} else if (line.startsWith("IMAGE:")) {
				image = line.substring("IMAGE:".length()).trim();
			} else if (line.startsWith("PROPOSITION:")) {
				proposition = line.substring("PROPOSITION:".length()).trim();
			}
		}
		if (idee == null || idee.isEmpty()
				|| choix == null || choix.isEmpty()
				|| resume == null || resume.isEmpty()
				|| image == null) {
			return Optional.empty();
		}
		boolean veutImage = "oui".equalsIgnoreCase(image);
		if (!veutImage && !"non".equalsIgnoreCase(image)) {
			return Optional.empty();
		}
		String prop = proposition == null ? "" : proposition;
		if (veutImage && prop.isEmpty()) {
			return Optional.empty();
		}
		return Optional.of(new Paquet(idee, choix(choix), resume, veutImage, prop));
	}

	static Optional<Lu> lire(String brut) {
		if (brut == null || brut.isBlank()) {
			return Optional.empty();
		}
		String texte = null;
		String marque = null;
		String attendu = null;
		String choix = null;
		boolean autre = false;
		for (String line : brut.split("\\R")) {
			if (line.startsWith("TEXTE:")) {
				texte = line.substring("TEXTE:".length()).trim();
			} else if (line.startsWith("MARQUE:")) {
				marque = line.substring("MARQUE:".length()).trim();
			} else if (line.startsWith("ATTENDU:")) {
				attendu = line.substring("ATTENDU:".length()).trim();
			} else if (line.startsWith("CHOIX:")) {
				choix = line.substring("CHOIX:".length()).trim();
			} else if (line.startsWith("AUTRE:")) {
				autre = "oui".equalsIgnoreCase(line.substring("AUTRE:".length()).trim());
			}
		}
		if (texte == null || texte.isEmpty() || !marqueConnue(marque)) {
			return Optional.empty();
		}
		return Optional.of(new Lu(texte, marque, attendu, choix(choix), autre));
	}

	private static boolean marqueConnue(String marque) {
		return "avancee".equals(marque) || "hors-sujet".equals(marque) || "dangereux".equals(marque);
	}

	private static List<String> choix(String brut) {
		if (brut == null || brut.isEmpty()) {
			return List.of();
		}
		List<String> options = new ArrayList<>();
		for (String part : brut.split("\\|")) {
			String trimmed = part.trim();
			if (!trimmed.isEmpty()) {
				options.add(trimmed);
			}
		}
		return List.copyOf(options);
	}

	static boolean ouiNon(String attendu) {
		return "oui-non".equals(attendu);
	}

	static boolean choixValide(String attendu, List<String> choix) {
		if (attendu == null) {
			return false;
		}
		if ("libre".equals(attendu)) {
			return true;
		}
		return "choix".equals(attendu) && choix.size() >= 2;
	}

	static String normalise(String text) {
		return text == null ? "" : text.trim().toLowerCase(Locale.ROOT);
	}
}
