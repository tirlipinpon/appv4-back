package com.appv4.auth.application.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Enveloppe renvoyée par le guide (BACK-85).
 *
 * <p><b>Business :</b> l'API ne devine pas la marque en lisant la phrase de l'enfant.
 * <p><b>Technique :</b> lignes TEXTE, MARQUE, ATTENDU, CHOIX, AUTRE.
 */
final class EnveloppeProjet {

	private static final Pattern CHOIX_INLINE = Pattern.compile(
			"(?i)(?:\\bChoisis\\s*:\\s*)?CHOIX:\\s*(.+)$",
			Pattern.DOTALL);

	record Lu(String texte, String marque, String attendu, List<String> choix, boolean autre) {
	}

	record ChoixDetache(String texte, String choixBrut) {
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
		if (image == null || image.isBlank()) {
			image = "non";
		}
		if (idee == null || idee.isEmpty()
				|| choix == null || choix.isEmpty()
				|| resume == null || resume.isEmpty()) {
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

	/**
	 * Plan de réalisation après Terminer.
	 *
	 * <p><b>Business :</b> l'enfant reçoit un cheminement adapté à son âge et à ses choix.
	 * <p><b>Technique :</b> bloc {@code PLAN:} sur une ou plusieurs lignes.
	 */
	static Optional<String> plan(String brut) {
		if (brut == null || brut.isBlank()) {
			return Optional.empty();
		}
		StringBuilder plan = null;
		for (String line : brut.split("\\R", -1)) {
			if (line.startsWith("PLAN:")) {
				plan = new StringBuilder(line.substring("PLAN:".length()).trim());
			} else if (plan != null) {
				String trimmed = line.trim();
				if (trimmed.startsWith("IDEE:") || trimmed.startsWith("RESUME:")
						|| trimmed.startsWith("CHOIX:") || trimmed.startsWith("IMAGE:")
						|| trimmed.startsWith("PROPOSITION:") || trimmed.startsWith("TEXTE:")
						|| trimmed.startsWith("MARQUE:") || trimmed.startsWith("ATTENDU:")) {
					break;
				}
				if (!trimmed.isEmpty()) {
					if (plan.length() > 0) {
						plan.append('\n');
					}
					plan.append(trimmed);
				}
			}
		}
		if (plan == null || plan.isEmpty()) {
			return Optional.empty();
		}
		return Optional.of(plan.toString());
	}

	/**
	 * Si le modèle a oublié {@code PLAN:} mais a renvoyé un cheminement lisible.
	 */
	static Optional<String> recupererPlan(String brut) {
		if (brut == null || brut.isBlank() || brut.contains("PLAN:")) {
			return Optional.empty();
		}
		String compact = brut.trim();
		if (compact.length() < 24) {
			return Optional.empty();
		}
		// Fuite d'enveloppe (ATTENDU/CHOIX) = pas un plan utilisable.
		if (compact.contains("ATTENDU:") || compact.contains("CHOIX:") || compact.contains("MARQUE:")) {
			return Optional.empty();
		}
		boolean numerote = compact.lines().anyMatch(line -> line.trim().matches("^\\d+[.)].+"));
		if (!numerote) {
			return Optional.empty();
		}
		return Optional.of(compact);
	}

	/**
	 * Si le résumé n'a pas l'enveloppe, on garde l'idée et les choix déjà dits.
	 */
	static Optional<Paquet> recupererPaquet(String brut, String idea, List<String> choices) {
		if (idea == null || idea.isBlank() || choices == null || choices.isEmpty()) {
			return Optional.empty();
		}
		Optional<Paquet> strict = paquet(brut);
		if (strict.isPresent()) {
			return strict;
		}
		String resume = null;
		if (brut != null) {
			for (String line : brut.split("\\R")) {
				if (line.startsWith("RESUME:")) {
					String value = line.substring("RESUME:".length()).trim();
					if (!value.isEmpty()) {
						resume = value;
					}
					break;
				}
			}
			if (resume == null || resume.isEmpty()) {
				String prose = brut.trim().lines()
						.map(String::trim)
						.filter(line -> !line.isEmpty())
						.filter(line -> !line.startsWith("IDEE:") && !line.startsWith("CHOIX:")
								&& !line.startsWith("IMAGE:") && !line.startsWith("PROPOSITION:")
								&& !line.startsWith("RESUME:"))
						.findFirst()
						.orElse("");
				if (prose.length() >= 12) {
					resume = prose;
				}
			}
		}
		if (resume == null || resume.isEmpty()) {
			resume = idea.trim() + " : " + String.join(", ", choices);
		}
		return Optional.of(new Paquet(idea.trim(), List.copyOf(choices), resume, false, ""));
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
		boolean autreDit = false;
		StringBuilder horsLabel = new StringBuilder();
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
				autreDit = true;
				autre = "oui".equalsIgnoreCase(line.substring("AUTRE:".length()).trim());
			} else if (!line.isBlank()) {
				if (horsLabel.length() > 0) {
					horsLabel.append(' ');
				}
				horsLabel.append(line.trim());
			}
		}
		if (texte == null || texte.isEmpty()) {
			texte = horsLabel.toString().trim();
		}
		ChoixDetache detache = detacherChoix(texte);
		texte = detache.texte();
		if ((choix == null || choix.isBlank()) && detache.choixBrut() != null) {
			choix = detache.choixBrut();
		}
		List<String> options = choix(choix);
		if (options.isEmpty()) {
			options = extraireListeOu(texte);
		}
		if (!options.isEmpty()) {
			if (attendu == null || attendu.isBlank() || "libre".equals(attendu)) {
				attendu = "choix";
			}
			// Sans ligne AUTRE, l'enfant peut aussi écrire sa propre réponse.
			if (!autreDit) {
				autre = true;
			}
		}
		if (texte.isEmpty() || !marqueConnue(marque)) {
			return Optional.empty();
		}
		return Optional.of(new Lu(texte, marque, attendu, options, autre));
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
			String trimmed = part.trim().replaceAll("^[\\p{Punct}]+|[\\p{Punct}]+$", "");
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
		if (attendu == null || "libre".equals(attendu)) {
			return true;
		}
		return "choix".equals(attendu) && choix.size() >= 2;
	}

	static String normalise(String text) {
		return text == null ? "" : text.trim().toLowerCase(Locale.ROOT);
	}

	/**
	 * Si le modèle a oublié les labels mais a renvoyé une phrase utile.
	 *
	 * <p><b>Business :</b> le fil ne doit pas rester bloqué sur une prose claire du guide.
	 * <p><b>Technique :</b> reformulation / precision → {@code avancee} ; pas de recovery pour résumé / image.
	 */
	static Optional<Lu> recupererProse(String etape, String brut) {
		if (brut == null || brut.isBlank()) {
			return Optional.empty();
		}
		if (!"reformulation".equals(etape) && !"precision".equals(etape)) {
			return Optional.empty();
		}
		if (brut.contains("MARQUE:") || brut.contains("TEXTE:") || brut.contains("ATTENDU:")) {
			return Optional.empty();
		}
		String compact = brut.trim().lines()
				.map(String::trim)
				.filter(line -> !line.isEmpty())
				.reduce((a, b) -> a + " " + b)
				.orElse("");
		ChoixDetache detache = detacherChoix(compact);
		String texte = detache.texte();
		// Trop court = bruit (ex. « bonjour »), pas une reformulation / question utile.
		if (texte.length() < 16) {
			return Optional.empty();
		}
		List<String> options = choix(detache.choixBrut());
		if (options.size() < 2) {
			options = extraireListeOu(texte);
		}
		if (options.size() >= 2) {
			return Optional.of(new Lu(texte, "avancee", "choix", options, true));
		}
		String attendu = "precision".equals(etape) ? "libre" : null;
		return Optional.of(new Lu(texte, "avancee", attendu, List.of(), false));
	}

	/**
	 * Repère une énumération « A, B ou C » dans une question libre.
	 */
	static List<String> extraireListeOu(String texte) {
		if (texte == null || texte.isBlank()) {
			return List.of();
		}
		List<String> numerotes = new ArrayList<>();
		Matcher nums = Pattern.compile("(?i)(?:^|\\s)\\d+[.)]\\s*([\\p{L}'-]+)")
				.matcher(texte);
		while (nums.find()) {
			String item = nums.group(1).trim();
			if (!item.isEmpty() && item.length() <= 40) {
				numerotes.add(item);
			}
		}
		if (numerotes.size() >= 2) {
			return List.copyOf(numerotes);
		}
		// « options : petit | moyen | grand » sans label CHOIX:
		Matcher pipes = Pattern.compile("(?i)(?:options?|choix)\\s*:\\s*([^?!.]+)")
				.matcher(texte.trim());
		if (pipes.find()) {
			List<String> fromPipes = choix(pipes.group(1).trim());
			if (fromPipes.size() >= 2) {
				return fromPipes;
			}
		}
		if (texte.contains("|")) {
			List<String> fromPipes = choix(texte.replaceAll("(?i)^.*?:\\s*", "").trim());
			if (fromPipes.size() >= 2 && fromPipes.stream().allMatch(o -> o.length() <= 40)) {
				return fromPipes;
			}
		}
		String segment = null;
		Matcher entre = Pattern.compile("(?i)\\bentre\\s+(.+?)(?:\\s*[.?!]|$)")
				.matcher(texte.trim());
		if (entre.find()) {
			segment = entre.group(1).trim();
		}
		if (segment == null) {
			Matcher liste = Pattern.compile(
							"(?i)((?:(?:des|de la|de l'|du|un|une)\\s+)?[\\p{L}'-]+"
									+ "(?:\\s*,\\s*(?:(?:des|de la|de l'|du|un|une)\\s+)?[\\p{L}'-]+)+"
									+ "\\s+ou\\s+(?:(?:des|de la|de l'|du|un|une)\\s+)?[\\p{L}'-]+)")
					.matcher(texte.trim());
			if (liste.find()) {
				segment = liste.group(1).trim();
			}
		}
		if (segment == null) {
			return List.of();
		}
		segment = segment.replaceAll("(?i)\\s*Ça te pla[îi]t\\s*\\??\\s*$", "").trim();
		String[] parts = segment.split("(?i)\\s*,\\s*|\\s+ou\\s+|\\s+et\\s+");
		List<String> options = new ArrayList<>();
		for (String part : parts) {
			String cleaned = part.trim()
					.replaceAll("(?i)^(des|de la|de l'|du|un|une|le|la|les)\\s+", "")
					.replaceAll("^[\\p{Punct}]+|[\\p{Punct}]+$", "")
					.trim();
			if (!cleaned.isEmpty() && cleaned.length() <= 40) {
				options.add(cleaned);
			}
		}
		return options.size() >= 2 ? List.copyOf(options) : List.of();
	}

	/**
	 * Retire un {@code CHOIX:} collé dans la question pour en faire des boutons.
	 */
	static ChoixDetache detacherChoix(String texte) {
		if (texte == null || texte.isBlank()) {
			return new ChoixDetache("", null);
		}
		Matcher matcher = CHOIX_INLINE.matcher(texte.trim());
		if (!matcher.find()) {
			return new ChoixDetache(texte.trim(), null);
		}
		String avant = texte.trim().substring(0, matcher.start()).trim();
		String apres = matcher.group(1).trim();
		int coupe = indexOfLabel(apres);
		String choixBrut = coupe < 0 ? apres : apres.substring(0, coupe).trim();
		return new ChoixDetache(avant, choixBrut.isEmpty() ? null : choixBrut);
	}

	private static int indexOfLabel(String text) {
		int best = -1;
		for (String label : List.of("MARQUE:", "ATTENDU:", "AUTRE:", "TEXTE:")) {
			int at = text.indexOf(label);
			if (at >= 0 && (best < 0 || at < best)) {
				best = at;
			}
		}
		return best;
	}

	/**
	 * Format d'enveloppe exigé pour l'étape courante (ajouté à l'appel).
	 *
	 * <p><b>Business :</b> sans ce format, le modèle répond en français libre et le fil n'avance pas.
	 * <p><b>Technique :</b> texte collé après {@code AGE}/{@code ETAPE} dans le message system.
	 */
	static String demande(String etape) {
		return switch (etape == null ? "" : etape) {
			case "reformulation" -> """
					Sortie obligatoire, exactement ce format, sans phrase hors enveloppe :
					TEXTE: Tu veux un jeu de piste.
					MARQUE: avancee
					Remplace seulement le texte après TEXTE: par ta reformulation.
					MARQUE vaut avancee, hors-sujet ou dangereux.""";
			case "precision" -> """
					Sortie obligatoire, exactement ce format, sans phrase hors enveloppe.
					Pour préciser le projet (taille, lieu, matériau, style, but…), utilise TOUJOURS des boutons :
					TEXTE: Quelle taille aura ta cabane ?
					ATTENDU: choix
					CHOIX: petite | moyenne | grande
					AUTRE: oui
					MARQUE: avancee
					Règles :
					- ATTENDU: choix + CHOIX: au moins deux options courtes + AUTRE: oui (l'enfant peut aussi écrire).
					- Lis l'historique : ne redemande pas un point déjà tranché.
					- Ne pose pas « c'est bien ça ? » ici : la confirmation est déjà faite.
					- ATTENDU: libre seulement si aucune option concrète n'a de sens.
					- Ne mets jamais la liste d'options dans TEXTE.
					MARQUE vaut avancee, hors-sujet ou dangereux.""";
			case "resume" -> """
					Sortie obligatoire, exactement ce format, sans phrase hors enveloppe :
					IDEE: un jeu de piste
					CHOIX: dans un parc | avec des indices
					RESUME: Un jeu de piste dans un parc avec des indices.
					IMAGE: non
					IMAGE vaut oui ou non. Si oui, ajoute PROPOSITION: <phrase>.""";
			case "plan" -> """
					Sortie obligatoire, exactement ce format, sans phrase hors enveloppe :
					PLAN: 1. Prépare le matériel avec un adulte.
					2. Dessine ton idée sur une feuille.
					3. Fais la première étape simple.
					4. Montre ton travail à un adulte.
					Règles :
					- 3 à 6 étapes courtes, mots simples pour l'âge indiqué.
					- Seulement à partir de l'idée et des choix déjà dits dans le fil.
					- Rien de dangereux, pas d'outil interdit pour cet âge.
					- Pas de devoir scolaire, pas d'achat obligatoire.""";
			case "image" -> """
					Sortie obligatoire, uniquement l'un des deux blocs :
					REFUS: Je ne peux pas dessiner ça.
					ou
					IMAGE: <image en base64>
					Jamais les deux, jamais autre chose.""";
			default -> """
					Sortie obligatoire : uniquement l'enveloppe de l'étape, rien d'autre.""";
		};
	}
}
