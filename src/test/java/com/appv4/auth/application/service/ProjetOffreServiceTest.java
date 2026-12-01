package com.appv4.auth.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.appv4.auth.application.exception.AuthDomainException;
import com.appv4.auth.application.port.in.ProjetOffreUseCase.ProjetLecture;
import com.appv4.auth.application.port.out.ChildSessionTokenPort;
import com.appv4.auth.application.port.out.ChildSharePort;
import com.appv4.auth.application.port.out.ProjetFichePort;
import com.appv4.auth.application.port.out.ProjetFichePort.Fiche;

class ProjetOffreServiceTest {

	private static final Instant CREATED = Instant.parse("2026-12-01T10:00:00Z");

	private static final Instant SAME_DAY = Instant.parse("2026-12-01T12:00:00Z");

	private static final Instant DAY_SEVEN = Instant.parse("2026-12-08T12:00:00Z");

	private final MemoryFiches fiches = new MemoryFiches();

	private final ChildSharePort shares = mock(ChildSharePort.class);

	private final ChildSessionTokenPort tokens = mock(ChildSessionTokenPort.class);

	private ProjetOffreService service;

	@BeforeEach
	void serviceDuJour() {
		service = new ProjetOffreService(tokens, shares, fiches, Clock.fixed(SAME_DAY, ZoneOffset.UTC));
		when(tokens.read("jeton")).thenReturn(Optional.of(new ChildSessionTokenPort.ChildSession(7L)));
		fiches.put(fiche(9, false, false, false));
		when(shares.isReferent(1L, 7L)).thenReturn(true);
	}

	@Test
	void sousHuitAnsLaLectureNEnvoiePasDOffreEtLAutorisationNeGardeRien() {
		fiches.put(fiche(7, false, false, false));

		assertThat(service.lireEnfant("jeton")).isEqualTo(new ProjetLecture(false, false));
		assertThatThrownBy(() -> service.autoriser(1L, "parent", 7L, true))
				.isInstanceOf(AuthDomainException.class)
				.hasMessage(ProjetOffreService.TOO_YOUNG);
		assertThat(fiches.allowed).isFalse();
	}

	@Test
	void aNeufAnsLeJourDeLaFicheIlNYAPasDOffre() {
		assertThat(service.lireEnfant("jeton")).isEqualTo(new ProjetLecture(true, false));
	}

	@Test
	void septJoursDeParisPlusTardLOffreEstLa() {
		service = new ProjetOffreService(tokens, shares, fiches, Clock.fixed(DAY_SEVEN, ZoneOffset.UTC));

		assertThat(service.lireParent(1L, "parent", 7L)).isEqualTo(new ProjetLecture(true, true));
	}

	@Test
	void leReferentAutorisePuisRetireAvantUnProjet() {
		assertThat(service.autoriser(1L, "parent", 7L, true)).isEqualTo(new ProjetLecture(true, true));
		assertThat(service.autoriser(1L, "parent", 7L, false)).isEqualTo(new ProjetLecture(true, false));
		assertThat(fiches.allowed).isFalse();
	}

	@Test
	void apresUnProjetLAutorisationNeSeRetirePlus() {
		fiches.put(fiche(9, true, true, false));

		assertThatThrownBy(() -> service.autoriser(1L, "parent", 7L, false))
				.hasMessage(ProjetOffreService.OFFER_LOCKED);
		assertThat(fiches.allowed).isTrue();
	}

	@Test
	void unProjetOuvertFermeLOffreMemeApresSeptJours() {
		fiches.put(fiche(9, true, true, true));
		service = new ProjetOffreService(tokens, shares, fiches, Clock.fixed(DAY_SEVEN, ZoneOffset.UTC));

		assertThat(service.lireEnfant("jeton")).isEqualTo(new ProjetLecture(true, false));
	}

	@Test
	void repasserSousHuitAnsCacheSansEffacerLAutorisation() {
		fiches.put(fiche(7, true, false, false));

		assertThat(service.lireParent(1L, "parent", 7L)).isEqualTo(new ProjetLecture(false, false));
		assertThat(fiches.allowed).isTrue();

		fiches.put(fiche(9, true, false, false));
		assertThat(service.lireParent(1L, "parent", 7L)).isEqualTo(new ProjetLecture(true, true));
	}

	@Test
	void unParentEnPartageLitEtNeDecidePas() {
		when(shares.isReferent(2L, 7L)).thenReturn(false);
		when(shares.holds(2L, 7L)).thenReturn(true);
		fiches.owned = false;

		assertThat(service.lireParent(2L, "parent", 7L)).isEqualTo(new ProjetLecture(true, false));
		assertThatThrownBy(() -> service.autoriser(2L, "parent", 7L, true))
				.hasMessage(ParentChildrenService.ONLY_REFERENT);
		assertThat(fiches.allowed).isFalse();
	}

	@Test
	void unProfesseurEstRefuseCommeLesAutresLecturesParent() {
		assertThatThrownBy(() -> service.lireParent(3L, "teacher", 7L))
				.hasMessage(SpaceAccess.DENIED);
	}

	private static Fiche fiche(int age, boolean allowed, boolean ever, boolean open) {
		return new Fiche(age, CREATED, true, allowed, open, ever);
	}

	private static final class MemoryFiches implements ProjetFichePort {
		private final Map<Long, Fiche> rows = new HashMap<>();
		private boolean allowed;
		private boolean owned = true;

		void put(Fiche fiche) {
			rows.put(7L, fiche);
			allowed = fiche.offerAllowed();
		}

		@Override
		public Optional<Fiche> find(long childId) {
			return Optional.ofNullable(rows.get(childId));
		}

		@Override
		public boolean owned(long parentUserId, long childId) {
			return owned && childId == 7L;
		}

		@Override
		public void allow(long childId, boolean next) {
			allowed = next;
			Fiche current = rows.get(childId);
			rows.put(childId, new Fiche(
					current.age(), current.createdAt(), current.active(), next, current.open(), current.ever()));
		}
	}
}
