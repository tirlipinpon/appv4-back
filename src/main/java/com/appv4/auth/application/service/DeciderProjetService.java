package com.appv4.auth.application.service;

import java.util.Base64;
import java.util.List;

import org.springframework.transaction.annotation.Transactional;

import com.appv4.auth.application.exception.AuthDomainException;
import com.appv4.auth.application.exception.AuthErrorCode;
import com.appv4.auth.application.port.in.DeciderProjetUseCase;
import com.appv4.auth.application.port.in.MenerProjetUseCase.Clos;
import com.appv4.auth.application.port.in.MenerProjetUseCase.Ouvert;
import com.appv4.auth.application.port.in.MenerProjetUseCase.Pack;
import com.appv4.auth.application.port.in.MenerProjetUseCase.ProjetVue;
import com.appv4.auth.application.port.in.ProjetOffreUseCase;
import com.appv4.auth.application.port.in.ProjetOffreUseCase.ProjetLecture;
import com.appv4.auth.application.port.out.AuthUserAccountPort;
import com.appv4.auth.application.port.out.ChildProgressPort;
import com.appv4.auth.application.port.out.ChildSharePort;
import com.appv4.auth.application.port.out.ProjetFichePort;
import com.appv4.auth.application.port.out.ProjetFichePort.Fiche;
import com.appv4.auth.application.port.out.ProjetImagePort;
import com.appv4.auth.application.port.out.ProjetMessagePort;
import com.appv4.auth.application.port.out.ProjetSessionPort;
import com.appv4.auth.application.port.out.ProjetSessionPort.Session;

/**
 * Arrêt et validation côté parent (BACK-88).
 *
 * <p><b>Business :</b> seul le référent arrête ou valide. Valider un fini une fois ajoute le badge et 50 XP.
 * <p><b>Technique :</b> même lecture que l'enfant pour le fil, les images et le paquet.
 * <p><b>Métier / flow :</b> JWT → référent → session → badge / XP.
 */
public class DeciderProjetService implements DeciderProjetUseCase {

	public static final String PAS_OUVERT = "Aucun Projet ouvert.";

	public static final String PAS_FINI = "Seul un Projet fini peut être validé.";

	public static final String DEJA_VALIDE = "Ce Projet a déjà été validé.";

	public static final String PROJET_INCONNU = "Projet inconnu.";

	public static final int XP_VALIDATION = 50;

	private final ProjetOffreUseCase offre;

	private final ChildSharePort shares;

	private final ProjetFichePort fiches;

	private final ProjetSessionPort sessions;

	private final ProjetImagePort images;

	private final ProjetMessagePort messages;

	private final AuthUserAccountPort accounts;

	private final ChildBadgeProgress badges;

	private final ChildProgressPort progress;

	public DeciderProjetService(
			ProjetOffreUseCase offre,
			ChildSharePort shares,
			ProjetFichePort fiches,
			ProjetSessionPort sessions,
			ProjetImagePort images,
			ProjetMessagePort messages,
			AuthUserAccountPort accounts,
			ChildBadgeProgress badges,
			ChildProgressPort progress) {
		this.offre = offre;
		this.shares = shares;
		this.fiches = fiches;
		this.sessions = sessions;
		this.images = images;
		this.messages = messages;
		this.accounts = accounts;
		this.badges = badges;
		this.progress = progress;
	}

	@Override
	@Transactional(readOnly = true)
	public ProjetVue lire(long userId, String activeRole, long childId) {
		ProjetLecture lecture = offre.lireParent(userId, activeRole, childId);
		return vue(lecture, childId);
	}

	@Override
	@Transactional
	public ProjetVue arreter(long userId, String activeRole, long childId) {
		requireParent(activeRole);
		requireReferent(userId, childId);
		Fiche fiche = fiches.find(childId)
				.orElseThrow(() -> new AuthDomainException(AuthErrorCode.NOT_FOUND, ParentChildrenService.CHILD_UNKNOWN));
		if (fiche.age() < 8) {
			throw new AuthDomainException(AuthErrorCode.BAD_REQUEST, ProjetOffreService.TOO_YOUNG);
		}
		Session session = sessions.findOpen(childId)
				.orElseThrow(() -> new AuthDomainException(AuthErrorCode.CONFLICT, PAS_OUVERT));
		String name = accounts.findById(userId)
				.map(account -> account.displayName() == null ? "" : account.displayName().trim())
				.filter(text -> !text.isEmpty())
				.orElse("parent");
		session.state("arrete");
		session.stopPhrase("Arrêté par " + name + ".");
		sessions.save(session);
		return vue(offre.lireParent(userId, activeRole, childId), childId);
	}

	@Override
	@Transactional
	public ProjetVue valider(long userId, String activeRole, long childId, long projectId) {
		requireParent(activeRole);
		requireReferent(userId, childId);
		Fiche fiche = fiches.find(childId)
				.orElseThrow(() -> new AuthDomainException(AuthErrorCode.NOT_FOUND, ParentChildrenService.CHILD_UNKNOWN));
		if (fiche.age() < 8) {
			throw new AuthDomainException(AuthErrorCode.BAD_REQUEST, ProjetOffreService.TOO_YOUNG);
		}
		Session session = sessions.findById(projectId)
				.filter(row -> row.childId() == childId)
				.orElseThrow(() -> new AuthDomainException(AuthErrorCode.NOT_FOUND, PROJET_INCONNU));
		if (!"fini".equals(session.state())) {
			throw new AuthDomainException(AuthErrorCode.BAD_REQUEST, PAS_FINI);
		}
		if (session.validated()) {
			throw new AuthDomainException(AuthErrorCode.CONFLICT, DEJA_VALIDE);
		}
		session.validated(true);
		sessions.save(session);
		badges.noteProjetValide(childId);
		progress.addXp(childId, XP_VALIDATION);
		return vue(offre.lireParent(userId, activeRole, childId), childId);
	}

	private ProjetVue vue(ProjetLecture lecture, long childId) {
		if (!lecture.visible()) {
			return new ProjetVue(false, false, null, List.of());
		}
		Session open = sessions.findOpen(childId).orElse(null);
		Ouvert ouvert = null;
		if (open != null) {
			ouvert = new Ouvert(
					open.id(),
					open.step(),
					open.question(),
					open.understood(),
					open.attendu(),
					List.copyOf(open.options()),
					List.copyOf(open.choices()),
					pack(open),
					null,
					encode(images.list(open.id())),
					List.copyOf(messages.bodies(open.id())),
					open.createdAt(),
					open.shownIdea());
		}
		List<Clos> clos = sessions.findClosed(childId).stream()
				.map(session -> new Clos(
						session.id(),
						session.state(),
						pack(session),
						encode(images.list(session.id())),
						List.copyOf(messages.bodies(session.id())),
						session.stopPhrase().isEmpty() ? null : session.stopPhrase(),
						session.validated(),
						session.createdAt(),
						session.shownIdea()))
				.toList();
		return new ProjetVue(true, ouvert == null && lecture.offer(), ouvert, clos);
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

	private void requireReferent(long userId, long childId) {
		if (fiches.find(childId).isEmpty() || !holds(userId, childId)) {
			throw new AuthDomainException(AuthErrorCode.NOT_FOUND, ParentChildrenService.CHILD_UNKNOWN);
		}
		if (!referent(userId, childId)) {
			throw new AuthDomainException(AuthErrorCode.BAD_REQUEST, ParentChildrenService.ONLY_REFERENT);
		}
	}

	private boolean holds(long userId, long childId) {
		return shares.holds(userId, childId) || fiches.owned(userId, childId);
	}

	private boolean referent(long userId, long childId) {
		if (shares.isReferent(userId, childId)) {
			return true;
		}
		if (shares.holds(userId, childId)) {
			return false;
		}
		return fiches.owned(userId, childId);
	}

	private static void requireParent(String activeRole) {
		if (!ActiveRoles.PARENT.equals(activeRole)) {
			throw new AuthDomainException(AuthErrorCode.FORBIDDEN, SpaceAccess.DENIED);
		}
	}
}
