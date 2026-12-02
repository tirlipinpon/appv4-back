package com.appv4.auth.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.appv4.auth.application.exception.AuthDomainException;
import com.appv4.auth.application.port.in.MenerProjetUseCase.ProjetVue;
import com.appv4.auth.application.port.in.ProjetOffreUseCase;
import com.appv4.auth.application.port.in.ProjetOffreUseCase.ProjetLecture;
import com.appv4.auth.application.port.out.AuthUserAccountPort;
import com.appv4.auth.application.port.out.AuthUserAccountPort.AuthUserAccount;
import com.appv4.auth.application.port.out.ChildProgressPort;
import com.appv4.auth.application.port.out.ChildSharePort;
import com.appv4.auth.application.port.out.ProjetFichePort;
import com.appv4.auth.application.port.out.ProjetFichePort.Fiche;
import com.appv4.auth.application.port.out.ProjetImagePort;
import com.appv4.auth.application.port.out.ProjetMessagePort;
import com.appv4.auth.application.port.out.ProjetSessionPort;
import com.appv4.auth.application.port.out.ProjetSessionPort.Session;

class DeciderProjetServiceTest {

	private static final Instant CREATED = Instant.parse("2026-12-01T10:00:00Z");

	private final ProjetOffreUseCase offre = mock(ProjetOffreUseCase.class);

	private final ChildSharePort shares = mock(ChildSharePort.class);

	private final ProjetFichePort fiches = mock(ProjetFichePort.class);

	private final AuthUserAccountPort accounts = mock(AuthUserAccountPort.class);

	private final ChildBadgeProgress badges = mock(ChildBadgeProgress.class);

	private final ChildProgressPort progress = mock(ChildProgressPort.class);

	private final MemorySessions sessions = new MemorySessions();

	private final MemoryImages images = new MemoryImages();

	private final MemoryMessages messages = new MemoryMessages();

	private DeciderProjetService service;

	@BeforeEach
	void referentParent() {
		service = new DeciderProjetService(
				offre, shares, fiches, sessions, images, messages, accounts, badges, progress);
		when(offre.lireParent(1L, "parent", 7L)).thenReturn(new ProjetLecture(true, false));
		when(fiches.find(7L)).thenReturn(Optional.of(new Fiche(9, CREATED, true, true, true, true)));
		when(fiches.owned(1L, 7L)).thenReturn(true);
		when(shares.isReferent(1L, 7L)).thenReturn(true);
		when(accounts.findById(1L)).thenReturn(Optional.of(new AuthUserAccount(1L, "a@b.c", "Camille", true)));
	}

	@Test
	void arreterPoseLaPhraseEtRefuseUnSecondCoup() {
		Session open = sessions.create(7L, "idée");
		open.idea("jeu");
		open.createdAt(Instant.parse("2026-12-01T08:15:00Z"));
		sessions.save(open);

		ProjetVue vue = service.arreter(1L, "parent", 7L);

		assertThat(vue.open()).isNull();
		assertThat(vue.closed()).hasSize(1);
		assertThat(vue.closed().get(0).state()).isEqualTo("arrete");
		assertThat(vue.closed().get(0).stopPhrase()).isEqualTo("Arrêté par Camille.");
		assertThat(vue.closed().get(0).createdAt()).isEqualTo(Instant.parse("2026-12-01T08:15:00Z"));
		assertThat(vue.closed().get(0).idea()).isEqualTo("jeu");
		assertThatThrownBy(() -> service.arreter(1L, "parent", 7L))
				.isInstanceOf(AuthDomainException.class)
				.hasMessage(DeciderProjetService.PAS_OUVERT);
	}

	@Test
	void validerUnFiniMonteLeBadgeEtAjouteCinquanteXp() {
		Session fini = sessions.create(7L, "idée");
		fini.state("fini");
		fini.packIdea("jeu");
		fini.packChoices(List.of("parc"));
		fini.packResume("Un jeu.");
		sessions.save(fini);

		ProjetVue vue = service.valider(1L, "parent", 7L, fini.id());

		assertThat(vue.closed().get(0).validated()).isTrue();
		verify(badges).noteProjetValide(7L);
		verify(progress).addXp(7L, 50);
		assertThatThrownBy(() -> service.valider(1L, "parent", 7L, fini.id()))
				.isInstanceOf(AuthDomainException.class)
				.hasMessage(DeciderProjetService.DEJA_VALIDE);
		verify(badges, times(1)).noteProjetValide(7L);
		verify(progress, times(1)).addXp(7L, 50);
	}

	@Test
	void lasseOuArreteNeSeValidePas() {
		Session lasse = sessions.create(7L, "idée");
		lasse.state("lasse");
		sessions.save(lasse);
		assertThatThrownBy(() -> service.valider(1L, "parent", 7L, lasse.id()))
				.hasMessage(DeciderProjetService.PAS_FINI);

		Session arrete = sessions.create(7L, "idée");
		arrete.state("arrete");
		sessions.save(arrete);
		assertThatThrownBy(() -> service.valider(1L, "parent", 7L, arrete.id()))
				.hasMessage(DeciderProjetService.PAS_FINI);
		verify(badges, never()).noteProjetValide(7L);
		verify(progress, never()).addXp(7L, 50);
	}

	@Test
	void partageLitSansArreterNiValider() {
		when(shares.isReferent(2L, 7L)).thenReturn(false);
		when(shares.holds(2L, 7L)).thenReturn(true);
		when(fiches.owned(2L, 7L)).thenReturn(false);
		when(offre.lireParent(2L, "parent", 7L)).thenReturn(new ProjetLecture(true, false));
		Session open = sessions.create(7L, "idée");
		sessions.save(open);

		assertThat(service.lire(2L, "parent", 7L).open().id()).isEqualTo(open.id());
		assertThatThrownBy(() -> service.arreter(2L, "parent", 7L))
				.hasMessage(ParentChildrenService.ONLY_REFERENT);
		open.state("fini");
		sessions.save(open);
		assertThatThrownBy(() -> service.valider(2L, "parent", 7L, open.id()))
				.hasMessage(ParentChildrenService.ONLY_REFERENT);
	}

	@Test
	void unProfesseurEstRefuseCommeLesAutresRoutesParent() {
		assertThatThrownBy(() -> service.arreter(1L, "teacher", 7L))
				.hasMessage(SpaceAccess.DENIED);
	}

	private static final class MemorySessions implements ProjetSessionPort {

		private final List<Session> rows = new ArrayList<>();

		private long next = 1;

		@Override
		public Optional<Session> findOpen(long childId) {
			return rows.stream()
					.filter(session -> session.childId() == childId && "ouvert".equals(session.state()))
					.findFirst();
		}

		@Override
		public Optional<Session> findById(long projectId) {
			return rows.stream().filter(session -> session.id() == projectId).findFirst();
		}

		@Override
		public List<Session> findClosed(long childId) {
			return rows.stream()
					.filter(session -> session.childId() == childId && !"ouvert".equals(session.state()))
					.sorted(Comparator.comparingLong((Session session) -> session.id()).reversed())
					.toList();
		}

		@Override
		public Session create(long childId, String question) {
			Session session = new Session(next++, childId, "ouvert", "idee", question, "libre");
			rows.add(session);
			return session;
		}

		@Override
		public void save(Session session) {
			for (int i = 0; i < rows.size(); i++) {
				if (rows.get(i).id() == session.id()) {
					rows.set(i, session);
					return;
				}
			}
			rows.add(session);
		}
	}

	private static final class MemoryImages implements ProjetImagePort {

		@Override
		public int count(long projectId) {
			return 0;
		}

		@Override
		public void save(long projectId, byte[] webp) {
		}

		@Override
		public List<byte[]> list(long projectId) {
			return List.of();
		}
	}

	private static final class MemoryMessages implements ProjetMessagePort {

		private final Map<Long, List<Ligne>> rows = new HashMap<>();

		@Override
		public void add(long projectId, String role, String body) {
			rows.computeIfAbsent(projectId, key -> new ArrayList<>()).add(new Ligne(role, body));
		}

		@Override
		public List<String> bodies(long projectId) {
			return lignes(projectId).stream()
					.filter(ligne -> "notice".equals(ligne.role()))
					.map(Ligne::body)
					.toList();
		}

		@Override
		public List<Ligne> lignes(long projectId) {
			return List.copyOf(rows.getOrDefault(projectId, List.of()));
		}
	}
}
