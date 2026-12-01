package com.appv4.auth.application.service;

import java.util.ArrayList;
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
import com.appv4.auth.application.port.out.ChildSessionTokenPort;
import com.appv4.auth.application.port.out.ProjetFichePort;
import com.appv4.auth.application.port.out.ProjetFichePort.Fiche;
import com.appv4.auth.application.port.out.ProjetSessionPort;
import com.appv4.auth.application.port.out.ProjetSessionPort.Session;
import com.appv4.auth.application.service.EnveloppeProjet.Lu;

/**
 * Mène le fil jusqu'aux choix (BACK-85).
 *
 * <p><b>Business :</b> créer ne demande pas au modèle. Confirmer l'idée ouvre une question à la fois.
 * <p><b>Technique :</b> le guide est le besoin {@code project-dialogue}. Une enveloppe cassée ne change pas l'étape.
 * <p><b>Métier / flow :</b> offre → idée → vérification → choix. Le résumé vient après.
 */
public class MenerProjetService implements MenerProjetUseCase {

	public static final String QUESTION_IDEE =
			"Quel projet aimerais-tu réaliser ? Tu peux me raconter ton idée en deux ou trois phrases.";

	public static final String QUESTION_CONFIRM = "C'est bien ce que tu veux faire ?";

	public static final String QUESTION_PRECISER = "Qu'est-ce que tu veux corriger ou préciser ?";

	public static final String QUESTION_INTERET = "Veux-tu fermer ce projet, car tu ne sembles plus intéressé ?";

	public static final String PAS_D_OFFRE = "Pas d'offre.";

	public static final String DEJA_OUVERT = "Un Projet est déjà ouvert.";

	public static final String AUCUN_OUVERT = "Aucun Projet ouvert.";

	static final String BESOIN = "project-dialogue";

	private final ProjetOffreUseCase offre;

	private final ChildSessionTokenPort tokens;

	private final ProjetFichePort fiches;

	private final ProjetSessionPort sessions;

	private final DemanderBesoinUseCase guide;

	public MenerProjetService(
			ProjetOffreUseCase offre,
			ChildSessionTokenPort tokens,
			ProjetFichePort fiches,
			ProjetSessionPort sessions,
			DemanderBesoinUseCase guide) {
		this.offre = offre;
		this.tokens = tokens;
		this.fiches = fiches;
		this.sessions = sessions;
		this.guide = guide;
	}

	@Override
	@Transactional(readOnly = true)
	public ProjetVue lire(String rawToken) {
		long childId = childId(rawToken);
		ProjetLecture lecture = offre.lireEnfant(rawToken);
		if (!lecture.visible()) {
			return new ProjetVue(false, false, null);
		}
		return vue(lecture, sessions.findOpen(childId).orElse(null));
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
		return vue(new ProjetLecture(true, false), session);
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
			case "interet" -> interet(session, trimmed);
			default -> {
			}
		}
		sessions.save(session);
		ProjetLecture apres = offre.lireEnfant(rawToken);
		return vue(apres, "ouvert".equals(session.state()) ? session : null);
	}

	private void libre(Session session, Fiche fiche, String text) {
		if (text.isEmpty() || meme(text, session.lastAnswer())) {
			sansAvancee(session, fiche);
			return;
		}
		Lu lu = appeler(fiche, "reformulation", fil(session, text));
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
		if ("choix".equals(session.attendu()) && !choixAccepte(session, text)) {
			return;
		}
		if (text.isEmpty() || meme(text, session.lastAnswer())) {
			sansAvancee(session, fiche);
			return;
		}
		if (session.choixRepeats() >= limite(fiche.age())) {
			return;
		}
		Lu lu = appeler(fiche, "precision", fil(session, text));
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
		poserQuestion(session, lu);
	}

	private void interet(Session session, String text) {
		String normalise = EnveloppeProjet.normalise(text);
		if ("oui".equals(normalise)) {
			session.state("lasse");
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

	private void ouvrirChoix(Session session, Fiche fiche) {
		Lu lu = appeler(fiche, "precision", fil(session, session.idea()));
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

	private Lu appeler(Fiche fiche, String etape, List<MessageIa> fil) {
		List<MessageIa> messages = new ArrayList<>();
		messages.add(new MessageIa("system", "AGE: " + fiche.age() + "\nETAPE: " + etape));
		messages.addAll(fil);
		try {
			ReponseIa reponse = guide.demander(BESOIN, messages);
			return EnveloppeProjet.lire(reponse.texte()).orElse(null);
		} catch (BesoinIaException ex) {
			throw new AuthDomainException(AuthErrorCode.BAD_REQUEST, ex.getMessage());
		}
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
				&& !QUESTION_INTERET.equals(question);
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

	private ProjetVue vue(ProjetLecture lecture, Session session) {
		if (!lecture.visible()) {
			return new ProjetVue(false, false, null);
		}
		if (session == null || !"ouvert".equals(session.state())) {
			return new ProjetVue(true, lecture.offer(), null);
		}
		return new ProjetVue(true, false, new Ouvert(
				session.id(),
				session.step(),
				session.question(),
				session.understood(),
				session.attendu(),
				List.copyOf(session.options()),
				List.copyOf(session.choices())));
	}

	private long childId(String rawToken) {
		return tokens.read(rawToken).orElseThrow(this::invalidSession).childId();
	}

	private AuthDomainException invalidSession() {
		return new AuthDomainException(AuthErrorCode.UNAUTHORIZED, LoginChildService.INVALID_SESSION_MESSAGE);
	}
}
