package com.appv4.auth.application.service;

import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

import org.springframework.transaction.annotation.Transactional;

import com.appv4.ai.application.BesoinIaException;
import com.appv4.ai.application.MessageIa;
import com.appv4.ai.application.ReponseIa;
import com.appv4.ai.application.port.in.DemanderBesoinUseCase;
import com.appv4.auth.application.exception.AuthDomainException;
import com.appv4.auth.application.exception.AuthErrorCode;
import com.appv4.auth.application.port.in.MenerProjetUseCase;
import com.appv4.auth.application.port.in.ProjetOffreUseCase;
import com.appv4.auth.application.port.in.ProjetOffreUseCase.ProjetLecture;
import com.appv4.auth.application.port.out.ChildProgressPort;
import com.appv4.auth.application.port.out.ChildSessionTokenPort;
import com.appv4.auth.application.port.out.ProjetFichePort;
import com.appv4.auth.application.port.out.ProjetFichePort.Fiche;
import com.appv4.auth.application.port.out.ProjetImagePort;
import com.appv4.auth.application.port.out.ProjetMessagePort;
import com.appv4.auth.application.port.out.ProjetSessionPort;
import com.appv4.auth.application.port.out.ProjetSessionPort.Session;
import com.appv4.auth.application.service.EnveloppeProjet.ImageLu;
import com.appv4.auth.application.service.EnveloppeProjet.Lu;
import com.appv4.auth.application.service.EnveloppeProjet.Paquet;

/**
 * Mène le fil jusqu'à l'image (BACK-85, BACK-86, BACK-87).
 *
 * <p><b>Business :</b> l'image n'arrive qu'après le résumé, et seulement s'il reste du quota.
 * <p><b>Technique :</b> {@code project-dialogue} puis {@code project-image}. Une enveloppe cassée ne change pas l'étape.
 * <p><b>Métier / flow :</b> offre → idée → choix → résumé → image éventuelle.
 */
public class MenerProjetService implements MenerProjetUseCase {

	public static final String QUESTION_IDEE =
			"Quel projet aimerais-tu réaliser ? Tu peux me raconter ton idée en deux ou trois phrases.";

	public static final String QUESTION_CONFIRM = "C'est bien ce que tu veux faire ?";

	public static final String QUESTION_PRECISER = "Qu'est-ce que tu veux corriger ou préciser ?";

	public static final String QUESTION_INTERET = "Veux-tu fermer ce projet, car tu ne sembles plus intéressé ?";

	public static final String QUOTA_MESSAGE = "Tu as utilisé les images de ce projet.";

	public static final String PAS_D_OFFRE = "Pas d'offre.";

	public static final String DEJA_OUVERT = "Un Projet est déjà ouvert.";

	public static final String AUCUN_OUVERT = "Aucun Projet ouvert.";

	public static final String PAS_DE_CHOIX = "Valide seulement quand tu as au moins un choix.";

	static final String BESOIN = "project-dialogue";

	static final String BESOIN_IMAGE = "project-image";

	static final String GESTE_VALIDER = "valider";

	static final String GESTE_TERMINER = "terminer";

	static final String GESTE_REVENIR = "revenir";

	static final String GESTE_CREER = "creer";

	static final String GESTE_PASSER = "passer";

	private final ProjetOffreUseCase offre;

	private final ChildSessionTokenPort tokens;

	private final ProjetFichePort fiches;

	private final ProjetSessionPort sessions;

	private final DemanderBesoinUseCase guide;

	private final ChildProgressPort progress;

	private final ProjetImagePort images;

	private final ProjetMessagePort messages;

	public MenerProjetService(
			ProjetOffreUseCase offre,
			ChildSessionTokenPort tokens,
			ProjetFichePort fiches,
			ProjetSessionPort sessions,
			DemanderBesoinUseCase guide,
			ChildProgressPort progress,
			ProjetImagePort images,
			ProjetMessagePort messages) {
		this.offre = offre;
		this.tokens = tokens;
		this.fiches = fiches;
		this.sessions = sessions;
		this.guide = guide;
		this.progress = progress;
		this.images = images;
		this.messages = messages;
	}

	@Override
	@Transactional(readOnly = true)
	public ProjetVue lire(String rawToken) {
		long childId = childId(rawToken);
		ProjetLecture lecture = offre.lireEnfant(rawToken);
		if (!lecture.visible()) {
			return new ProjetVue(false, false, null, List.of());
		}
		return vue(lecture, sessions.findOpen(childId).orElse(null), sessions.findClosed(childId));
	}

	@Override
	@Transactional
	public ProjetVue creer(String rawToken) {
		long childId = childId(rawToken);
		ProjetLecture lecture = offre.lireEnfant(rawToken);
		if (!lecture.visible()) {
			throw new AuthDomainException(AuthErrorCode.BAD_REQUEST, ProjetOffreService.TOO_YOUNG);
		}
		if (sessions.findOpen(childId).isPresent()) {
			throw new AuthDomainException(AuthErrorCode.CONFLICT, DEJA_OUVERT);
		}
		if (!lecture.offer()) {
			throw new AuthDomainException(AuthErrorCode.BAD_REQUEST, PAS_D_OFFRE);
		}
		Session session = sessions.create(childId, QUESTION_IDEE);
		return vue(new ProjetLecture(true, false), session, sessions.findClosed(childId));
	}

	@Override
	@Transactional
	public ProjetVue repondre(String rawToken, String text) {
		long childId = childId(rawToken);
		ProjetLecture lecture = offre.lireEnfant(rawToken);
		if (!lecture.visible()) {
			throw new AuthDomainException(AuthErrorCode.BAD_REQUEST, ProjetOffreService.TOO_YOUNG);
		}
		Fiche fiche = fiches.find(childId).filter(Fiche::active)
				.orElseThrow(this::invalidSession);
		Session session = sessions.findOpen(childId)
				.orElseThrow(() -> new AuthDomainException(AuthErrorCode.CONFLICT, AUCUN_OUVERT));
		String trimmed = text == null ? "" : text.trim();
		switch (session.step()) {
			case "idee", "preciser" -> libre(session, fiche, trimmed);
			case "verif" -> verif(session, fiche, trimmed);
			case "choix" -> choix(session, fiche, trimmed);
			case "resume" -> resume(session, fiche, trimmed);
			case "image" -> image(session, fiche, trimmed);
			case "interet" -> interet(session, fiche, trimmed);
			default -> {
			}
		}
		sessions.save(session);
		ProjetLecture apres = offre.lireEnfant(rawToken);
		Session open = "ouvert".equals(session.state()) ? session : null;
		return vue(apres, open, sessions.findClosed(childId));
	}

	private void libre(Session session, Fiche fiche, String text) {
		if (text.isEmpty() || meme(text, session.lastAnswer())) {
			sansAvancee(session, fiche);
			return;
		}
		Lu lu = appelerQuestion(fiche, "reformulation", fil(session, text));
		if (lu == null) {
			return;
		}
		session.lastAnswer(text);
		if ("avancee".equals(lu.marque())) {
			if ("idee".equals(session.step()) || session.idea().isEmpty()) {
				session.idea(text);
			}
			session.noProgress(0);
			session.step("verif");
			session.understood(lu.texte());
			session.question(QUESTION_CONFIRM);
			session.attendu("oui-non");
			session.options(List.of());
			session.autre(false);
			return;
		}
		if ("dangereux".equals(lu.marque())) {
			autreIdee(session, lu.texte());
		} else {
			session.step("idee");
			session.question(QUESTION_IDEE);
			session.attendu("libre");
			session.options(List.of());
			session.autre(false);
			session.understood("");
		}
		sansAvancee(session, fiche);
	}

	private void verif(Session session, Fiche fiche, String text) {
		String normalise = EnveloppeProjet.normalise(text);
		if ("oui".equals(normalise)) {
			ouvrirChoix(session, fiche);
			return;
		}
		if (!"non".equals(normalise)) {
			return;
		}
		int next = session.verifRepeats() + 1;
		session.verifRepeats(next);
		if (next >= limite(fiche.age())) {
			ouvrirChoix(session, fiche);
			return;
		}
		session.step("preciser");
		session.question(QUESTION_PRECISER);
		session.attendu("libre");
		session.options(List.of());
		session.autre(false);
	}

	private void choix(Session session, Fiche fiche, String text) {
		String normalise = EnveloppeProjet.normalise(text);
		if (GESTE_VALIDER.equals(normalise)) {
			if (session.choices().isEmpty()) {
				throw new AuthDomainException(AuthErrorCode.BAD_REQUEST, PAS_DE_CHOIX);
			}
			demanderResume(session, fiche, false);
			return;
		}
		if ("choix".equals(session.attendu()) && !choixAccepte(session, text)) {
			return;
		}
		if (text.isEmpty() || meme(text, session.lastAnswer())) {
			sansAvancee(session, fiche);
			return;
		}
		if (session.choixRepeats() >= limite(fiche.age())) {
			if (!session.choices().isEmpty()) {
				demanderResume(session, fiche, false);
			}
			return;
		}
		Lu lu = appelerQuestion(fiche, "precision", fil(session, text));
		if (lu == null) {
			return;
		}
		if (!"avancee".equals(lu.marque())) {
			session.lastAnswer(text);
			if ("dangereux".equals(lu.marque())) {
				autreIdee(session, lu.texte());
			} else {
				session.question(lu.texte());
			}
			sansAvancee(session, fiche);
			return;
		}
		if (!EnveloppeProjet.choixValide(lu.attendu(), lu.choix())) {
			return;
		}
		List<String> choices = new ArrayList<>(session.choices());
		choices.add(text);
		session.choices(choices);
		session.lastAnswer(text);
		session.noProgress(0);
		session.choixRepeats(session.choixRepeats() + 1);
		if (session.choixRepeats() >= limite(fiche.age())) {
			demanderResume(session, fiche, false);
			return;
		}
		poserQuestion(session, lu);
	}

	private void resume(Session session, Fiche fiche, String text) {
		String normalise = EnveloppeProjet.normalise(text);
		if (GESTE_TERMINER.equals(normalise) || GESTE_PASSER.equals(normalise)) {
			terminer(session, "fini");
			return;
		}
		if (!GESTE_REVENIR.equals(normalise)) {
			return;
		}
		int next = session.resumeRepeats() + 1;
		session.resumeRepeats(next);
		if (next >= limite(fiche.age())) {
			terminer(session, "fini");
			return;
		}
		session.step("choix");
		session.attendu("libre");
		session.options(List.of());
		session.autre(false);
		session.question(session.understood().isEmpty()
				? QUESTION_PRECISER
				: "Que veux-tu encore préciser ?");
		session.packIdea("");
		session.packChoices(List.of());
		session.packResume("");
		session.packImage(false);
		session.packProposition("");
	}

	private void image(Session session, Fiche fiche, String text) {
		String normalise = EnveloppeProjet.normalise(text);
		if (GESTE_PASSER.equals(normalise) || GESTE_TERMINER.equals(normalise)) {
			terminer(session, "fini");
			return;
		}
		if (!GESTE_CREER.equals(normalise)) {
			return;
		}
		if (images.count(session.id()) >= quota(session.childId())) {
			session.step("resume");
			session.question(session.packResume());
			session.attendu("terminer-revenir");
			return;
		}
		ImageLu lu = appelerImage(fiche, session);
		if (lu == null) {
			return;
		}
		if (lu.refus() != null) {
			messages.add(session.id(), "assistant", lu.refus());
			return;
		}
		var webp = WebpProjet.accepter(lu.imageBase64());
		if (webp.isEmpty()) {
			return;
		}
		images.save(session.id(), webp.get());
		terminer(session, "fini");
	}

	private void interet(Session session, Fiche fiche, String text) {
		String normalise = EnveloppeProjet.normalise(text);
		if ("oui".equals(normalise)) {
			demanderResume(session, fiche, true);
			return;
		}
		if (!"non".equals(normalise)) {
			return;
		}
		session.noProgress(0);
		session.step(session.heldStep());
		session.question(session.heldQuestion());
		session.attendu(session.heldAttendu());
		session.options(List.copyOf(session.heldOptions()));
		session.autre(session.heldAutre());
	}

	private void demanderResume(Session session, Fiche fiche, boolean lasse) {
		Paquet paquet = appelerPaquet(fiche, fil(session, null));
		if (paquet == null) {
			return;
		}
		session.packIdea(paquet.idee());
		session.packChoices(paquet.choix());
		session.packResume(paquet.resume());
		session.packImage(paquet.image());
		session.packProposition(paquet.proposition());
		session.noProgress(0);
		if (lasse) {
			terminer(session, "lasse");
			return;
		}
		if (paquet.image() && images.count(session.id()) < quota(session.childId())) {
			session.step("image");
			session.question(paquet.proposition());
			session.attendu("creer-passer");
			session.options(List.of());
			session.autre(false);
			return;
		}
		session.step("resume");
		session.question(paquet.resume());
		session.attendu("terminer-revenir");
		session.options(List.of());
		session.autre(false);
	}

	private void terminer(Session session, String state) {
		session.state(state);
	}

	private void ouvrirChoix(Session session, Fiche fiche) {
		Lu lu = appelerQuestion(fiche, "precision", fil(session, session.idea()));
		if (lu == null || !"avancee".equals(lu.marque()) || !EnveloppeProjet.choixValide(lu.attendu(), lu.choix())) {
			return;
		}
		session.noProgress(0);
		session.step("choix");
		poserQuestion(session, lu);
	}

	private void autreIdee(Session session, String texte) {
		session.step("idee");
		session.idea("");
		session.understood("");
		session.choices(List.of());
		session.options(List.of());
		session.autre(false);
		session.question(texte);
		session.attendu("libre");
		session.verifRepeats(0);
		session.choixRepeats(0);
		session.resumeRepeats(0);
		session.packIdea("");
		session.packChoices(List.of());
		session.packResume("");
		session.packImage(false);
		session.packProposition("");
	}

	private void poserQuestion(Session session, Lu lu) {
		session.question(lu.texte());
		session.attendu(lu.attendu() == null ? "libre" : lu.attendu());
		session.options(lu.choix());
		session.autre(lu.autre());
	}

	private void sansAvancee(Session session, Fiche fiche) {
		int next = session.noProgress() + 1;
		session.noProgress(next);
		if (next < limite(fiche.age()) || "interet".equals(session.step())) {
			return;
		}
		session.heldStep(session.step());
		session.heldQuestion(session.question());
		session.heldAttendu(session.attendu());
		session.heldOptions(List.copyOf(session.options()));
		session.heldAutre(session.autre());
		session.step("interet");
		session.question(QUESTION_INTERET);
		session.attendu("oui-non");
		session.options(List.of());
		session.autre(false);
	}

	private boolean choixAccepte(Session session, String text) {
		if (text.isEmpty()) {
			return false;
		}
		for (String option : session.options()) {
			if (option.equalsIgnoreCase(text)) {
				return true;
			}
		}
		return session.autre();
	}

	private Lu appelerQuestion(Fiche fiche, String etape, List<MessageIa> fil) {
		return EnveloppeProjet.lire(appeler(BESOIN, fiche.age(), etape, fil)).orElse(null);
	}

	private Paquet appelerPaquet(Fiche fiche, List<MessageIa> fil) {
		return EnveloppeProjet.paquet(appeler(BESOIN, fiche.age(), "resume", fil)).orElse(null);
	}

	private ImageLu appelerImage(Fiche fiche, Session session) {
		List<MessageIa> fil = new ArrayList<>();
		fil.add(new MessageIa("user", session.packIdea().isEmpty() ? session.idea() : session.packIdea()));
		for (String choice : session.packChoices().isEmpty() ? session.choices() : session.packChoices()) {
			fil.add(new MessageIa("user", choice));
		}
		try {
			return EnveloppeProjet.image(appeler(BESOIN_IMAGE, fiche.age(), "image", fil)).orElse(null);
		} catch (AuthDomainException ex) {
			return null;
		}
	}

	private String appeler(String besoin, int age, String etape, List<MessageIa> fil) {
		List<MessageIa> messages = new ArrayList<>();
		messages.add(new MessageIa("system", "AGE: " + age + "\nETAPE: " + etape));
		messages.addAll(fil);
		try {
			ReponseIa reponse = guide.demander(besoin, messages);
			return reponse.texte();
		} catch (BesoinIaException ex) {
			throw new AuthDomainException(AuthErrorCode.BAD_REQUEST, ex.getMessage());
		}
	}

	private int quota(long childId) {
		int xp = progress.findByChildId(childId).map(ChildProgressPort.StoredProgress::xpTotal).orElse(0);
		return 1 + xp / 50;
	}

	private static List<MessageIa> fil(Session session, String text) {
		List<MessageIa> messages = new ArrayList<>();
		if (!session.idea().isEmpty()) {
			messages.add(new MessageIa("user", session.idea()));
		}
		if (!session.understood().isEmpty()) {
			messages.add(new MessageIa("assistant", session.understood()));
		}
		for (String choice : session.choices()) {
			messages.add(new MessageIa("user", choice));
		}
		if (questionDuGuide(session)) {
			messages.add(new MessageIa("assistant", session.question()));
		}
		if (text != null && !text.isEmpty() && dernierDifferent(messages, text)) {
			messages.add(new MessageIa("user", text));
		}
		return messages;
	}

	private static boolean questionDuGuide(Session session) {
		String question = session.question();
		return question != null
				&& !question.isEmpty()
				&& !QUESTION_IDEE.equals(question)
				&& !QUESTION_CONFIRM.equals(question)
				&& !QUESTION_PRECISER.equals(question)
				&& !QUESTION_INTERET.equals(question)
				&& !"resume".equals(session.step())
				&& !"image".equals(session.step());
	}

	private static boolean dernierDifferent(List<MessageIa> messages, String text) {
		return messages.isEmpty() || !text.equals(messages.get(messages.size() - 1).texte());
	}

	private static boolean meme(String text, String previous) {
		return !previous.isEmpty() && EnveloppeProjet.normalise(text).equals(EnveloppeProjet.normalise(previous));
	}

	static int limite(int age) {
		if (age <= 9) {
			return 10;
		}
		if (age <= 14) {
			return 8;
		}
		return 6;
	}

	private ProjetVue vue(ProjetLecture lecture, Session open, List<Session> closed) {
		if (!lecture.visible()) {
			return new ProjetVue(false, false, null, List.of());
		}
		Ouvert ouvert = null;
		if (open != null && "ouvert".equals(open.state())) {
			ouvert = new Ouvert(
					open.id(),
					open.step(),
					open.question(),
					open.understood(),
					open.attendu(),
					List.copyOf(open.options()),
					List.copyOf(open.choices()),
					pack(open),
					notice(open),
					encode(images.list(open.id())),
					List.copyOf(messages.bodies(open.id())));
		}
		List<Clos> clos = closed.stream()
				.map(session -> new Clos(
						session.id(),
						session.state(),
						pack(session),
						encode(images.list(session.id())),
						List.copyOf(messages.bodies(session.id())),
						session.stopPhrase().isEmpty() ? null : session.stopPhrase(),
						session.validated()))
				.toList();
		boolean offer = ouvert == null && lecture.offer();
		return new ProjetVue(true, offer, ouvert, clos);
	}

	private String notice(Session session) {
		if (!"resume".equals(session.step()) || !session.packImage()) {
			return null;
		}
		if (images.count(session.id()) < quota(session.childId())) {
			return null;
		}
		return QUOTA_MESSAGE;
	}

	private static Pack pack(Session session) {
		if (!session.hasPack()) {
			return null;
		}
		return new Pack(
				session.packIdea(),
				List.copyOf(session.packChoices()),
				session.packResume(),
				session.packImage(),
				session.packProposition());
	}

	private static List<String> encode(List<byte[]> raw) {
		return raw.stream().map(bytes -> Base64.getEncoder().encodeToString(bytes)).toList();
	}

	private long childId(String rawToken) {
		return tokens.read(rawToken).orElseThrow(this::invalidSession).childId();
	}

	private AuthDomainException invalidSession() {
		return new AuthDomainException(AuthErrorCode.UNAUTHORIZED, LoginChildService.INVALID_SESSION_MESSAGE);
	}
}
