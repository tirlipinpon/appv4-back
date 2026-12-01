package com.appv4.auth.application.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;

import org.springframework.transaction.annotation.Transactional;

import com.appv4.auth.application.exception.AuthDomainException;
import com.appv4.auth.application.exception.AuthErrorCode;
import com.appv4.auth.application.port.in.ProjetOffreUseCase;
import com.appv4.auth.application.port.out.ChildSessionTokenPort;
import com.appv4.auth.application.port.out.ChildSharePort;
import com.appv4.auth.application.port.out.ProjetFichePort;
import com.appv4.auth.application.port.out.ProjetFichePort.Fiche;

/**
 * Décide si un enfant peut ouvrir un Projet (BACK-70).
 *
 * <p><b>Business :</b> sous 8 ans, rien. Ensuite, 7 jours de Paris, ou l'autorisation du référent.
 * <p><b>Technique :</b> pas d'appel au modèle. Une fiche arrêtée ne donne pas de lecture enfant.
 * <p><b>Métier / flow :</b> jeton → fiche → offre. Le parent en partage lit seulement.
 */
public class ProjetOffreService implements ProjetOffreUseCase {

	public static final String TOO_YOUNG = "Sous 8 ans, cet enfant n'a pas de Projet.";

	public static final String OFFER_LOCKED = "L'autorisation ne se retire plus une fois qu'un Projet a été créé.";

	private static final ZoneId PARIS = ZoneId.of("Europe/Paris");

	private final ChildSessionTokenPort tokens;

	private final ChildSharePort shares;

	private final ProjetFichePort fiches;

	private final Clock clock;

	public ProjetOffreService(
			ChildSessionTokenPort tokens,
			ChildSharePort shares,
			ProjetFichePort fiches,
			Clock clock) {
		this.tokens = tokens;
		this.shares = shares;
		this.fiches = fiches;
		this.clock = clock;
	}

	@Override
	@Transactional(readOnly = true)
	public ProjetLecture lireEnfant(String rawToken) {
		long childId = tokens.read(rawToken)
				.orElseThrow(this::invalidSession)
				.childId();
		Fiche fiche = fiches.find(childId).filter(Fiche::active).orElseThrow(this::invalidSession);
		return lecture(fiche);
	}

	@Override
	@Transactional(readOnly = true)
	public ProjetLecture lireParent(long userId, String activeRole, long childId) {
		requireParent(activeRole);
		Fiche fiche = requireHeld(userId, childId);
		return lecture(fiche);
	}

	@Override
	@Transactional
	public ProjetLecture autoriser(long userId, String activeRole, long childId, boolean allowed) {
		requireParent(activeRole);
		Fiche fiche = requireReferent(userId, childId);
		if (fiche.age() < 8) {
			throw new AuthDomainException(AuthErrorCode.BAD_REQUEST, TOO_YOUNG);
		}
		if (!allowed && fiche.ever()) {
			throw new AuthDomainException(AuthErrorCode.BAD_REQUEST, OFFER_LOCKED);
		}
		fiches.allow(childId, allowed);
		return lecture(new Fiche(
				fiche.age(),
				fiche.createdAt(),
				fiche.active(),
				allowed,
				fiche.open(),
				fiche.ever()));
	}

	private ProjetLecture lecture(Fiche fiche) {
		if (fiche.age() < 8) {
			return new ProjetLecture(false, false);
		}
		LocalDate created = fiche.createdAt().atZone(PARIS).toLocalDate();
		LocalDate today = clock.instant().atZone(PARIS).toLocalDate();
		boolean week = !today.isBefore(created.plusDays(7));
		boolean offer = !fiche.open() && (week || fiche.offerAllowed());
		return new ProjetLecture(true, offer);
	}

	private Fiche requireHeld(long userId, long childId) {
		Fiche fiche = fiches.find(childId)
				.orElseThrow(() -> new AuthDomainException(AuthErrorCode.NOT_FOUND, ParentChildrenService.CHILD_UNKNOWN));
		if (!holds(userId, childId)) {
			throw new AuthDomainException(AuthErrorCode.NOT_FOUND, ParentChildrenService.CHILD_UNKNOWN);
		}
		return fiche;
	}

	private Fiche requireReferent(long userId, long childId) {
		Fiche fiche = requireHeld(userId, childId);
		if (!referent(userId, childId)) {
			throw new AuthDomainException(AuthErrorCode.BAD_REQUEST, ParentChildrenService.ONLY_REFERENT);
		}
		return fiche;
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

	private AuthDomainException invalidSession() {
		return new AuthDomainException(AuthErrorCode.UNAUTHORIZED, LoginChildService.INVALID_SESSION_MESSAGE);
	}
}
