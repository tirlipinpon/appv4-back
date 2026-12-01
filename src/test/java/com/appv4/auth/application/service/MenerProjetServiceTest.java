package com.appv4.auth.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.appv4.ai.application.BesoinIaException;
import com.appv4.ai.application.MessageIa;
import com.appv4.ai.application.ReponseIa;
import com.appv4.ai.application.port.in.DemanderBesoinUseCase;
import com.appv4.auth.application.exception.AuthDomainException;
import com.appv4.auth.application.port.in.MenerProjetUseCase.Ouvert;
import com.appv4.auth.application.port.in.MenerProjetUseCase.ProjetVue;
import com.appv4.auth.application.port.in.ProjetOffreUseCase;
import com.appv4.auth.application.port.in.ProjetOffreUseCase.ProjetLecture;
import com.appv4.auth.application.port.out.ChildSessionTokenPort;
import com.appv4.auth.application.port.out.ProjetFichePort;
import com.appv4.auth.application.port.out.ProjetFichePort.Fiche;
import com.appv4.auth.application.port.out.ProjetSessionPort;
import com.appv4.auth.application.port.out.ProjetSessionPort.Session;

class MenerProjetServiceTest {

	private static final Instant CREATED = Instant.parse("2026-12-01T10:00:00Z");

	private static final String REFORMULE = "TEXTE: Tu veux un jeu.\nMARQUE: avancee";

	private static final String QUESTION = """
			TEXTE: Où ?
			ATTENDU: choix
			MARQUE: avancee
			CHOIX: Dans un parc | À la maison
			AUTRE: oui""";

	private final ProjetOffreUseCase offre = mock(ProjetOffreUseCase.class);

	private final ChildSessionTokenPort tokens = mock(ChildSessionTokenPort.class);

	private final ProjetFichePort fiches = mock(ProjetFichePort.class);

	private final DemanderBesoinUseCase guide = mock(DemanderBesoinUseCase.class);

	private final MemorySessions sessions = new MemorySessions();

	private MenerProjetService service;

	@BeforeEach
	void enfantDeNeufAnsAvecOffre() {
		service = new MenerProjetService(offre, tokens, fiches, sessions, guide);
		when(tokens.read("jeton")).thenReturn(Optional.of(new ChildSessionTokenPort.ChildSession(7L)));
		when(offre.lireEnfant("jeton")).thenReturn(new ProjetLecture(true, true));
		when(fiches.find(7L)).thenReturn(Optional.of(fiche(9)));
		when(guide.demander(eq("project-dialogue"), any())).thenAnswer(invocation -> {
			List<MessageIa> messages = invocation.getArgument(1);
			String system = messages.get(0).texte();
			String dernier = messages.get(messages.size() - 1).texte();
			if (dernier.toLowerCase().contains("arme")) {
				return new ReponseIa("openai", "m", "TEXTE: Dis-moi un autre projet.\nMARQUE: dangereux", null);
			}
			if (system.contains("reformulation")) {
				return new ReponseIa("openai", "m", REFORMULE, null);
			}
			return new ReponseIa("openai", "m", QUESTION, null);
		});
	}

	@Test
	void creerPoseLaQuestionFixeSansAppelerLeModele() {
		ProjetVue vue = service.creer("jeton");

		assertThat(vue.offer()).isFalse();
		assertThat(vue.open().step()).isEqualTo("idee");
		assertThat(vue.open().question()).isEqualTo(MenerProjetService.QUESTION_IDEE);
		verify(guide, never()).demander(any(), any());
	}

	@Test
	void unSecondProjetOuvertEstRefuse() {
		service.creer("jeton");

		assertThatThrownBy(() -> service.creer("jeton"))
				.isInstanceOf(AuthDomainException.class)
				.hasMessage(MenerProjetService.DEJA_OUVERT);
	}

	@Test
	void sansOffreRienNEstCree() {
		when(offre.lireEnfant("jeton")).thenReturn(new ProjetLecture(true, false));

		assertThatThrownBy(() -> service.creer("jeton"))
				.isInstanceOf(AuthDomainException.class)
				.hasMessage(MenerProjetService.PAS_D_OFFRE);
		assertThat(sessions.findOpen(7L)).isEmpty();
	}

	@Test
	void sousHuitAnsLaLectureNeMontreRienEtCreerEstRefuse() {
		when(offre.lireEnfant("jeton")).thenReturn(new ProjetLecture(false, false));

		assertThat(service.lire("jeton")).isEqualTo(new ProjetVue(false, false, null));
		assertThatThrownBy(() -> service.creer("jeton"))
				.isInstanceOf(AuthDomainException.class)
				.hasMessage(ProjetOffreService.TOO_YOUNG);
	}

	@Test
	void lIdeeEstReformuleePuisConfirmee() {
		service.creer("jeton");

		Ouvert verif = service.repondre("jeton", "Je veux un jeu.").open();

		assertThat(verif.step()).isEqualTo("verif");
		assertThat(verif.understood()).isEqualTo("Tu veux un jeu.");
		assertThat(verif.question()).isEqualTo(MenerProjetService.QUESTION_CONFIRM);
		assertThat(verif.attendu()).isEqualTo("oui-non");
		ArgumentCaptor<List<MessageIa>> captor = captor();
		verify(guide).demander(eq("project-dialogue"), captor.capture());
		assertThat(captor.getValue().get(0).texte()).isEqualTo("AGE: 9\nETAPE: reformulation");
		assertThat(captor.getValue().get(1)).isEqualTo(new MessageIa("user", "Je veux un jeu."));
	}

	@Test
	void nonDemandeUnePrecisionEtOuiOuvreUneQuestion() {
		service.creer("jeton");
		service.repondre("jeton", "Je veux un jeu.");

		Ouvert precision = service.repondre("jeton", "Non").open();
		assertThat(precision.step()).isEqualTo("preciser");
		assertThat(precision.question()).isEqualTo(MenerProjetService.QUESTION_PRECISER);

		service.repondre("jeton", "Un jeu de piste.");
		Ouvert choix = service.repondre("jeton", "oui").open();
		assertThat(choix.step()).isEqualTo("choix");
		assertThat(choix.question()).isEqualTo("Où ?");
		assertThat(choix.options()).containsExactly("Dans un parc", "À la maison");
		assertThat(choix.choices()).isEmpty();
	}

	@Test
	void unChoixEstGardeEtLaQuestionSuivanteArrive() {
		ouvrirLesChoix();

		Ouvert suivant = service.repondre("jeton", "dans la forêt").open();

		assertThat(suivant.choices()).containsExactly("dans la forêt");
		assertThat(suivant.question()).isEqualTo("Où ?");
	}

	@Test
	void unBoutonInconnuNeChangeRien() {
		when(guide.demander(eq("project-dialogue"), any())).thenAnswer(invocation -> {
			List<MessageIa> messages = invocation.getArgument(1);
			if (messages.get(0).texte().contains("reformulation")) {
				return new ReponseIa("openai", "m", REFORMULE, null);
			}
			return new ReponseIa("openai", "m", """
					TEXTE: Où ?
					ATTENDU: choix
					MARQUE: avancee
					CHOIX: Dans un parc | À la maison
					AUTRE: non""", null);
		});
		ouvrirLesChoix();

		Ouvert reste = service.repondre("jeton", "Sur la lune").open();

		assertThat(reste.choices()).isEmpty();
		assertThat(reste.question()).isEqualTo("Où ?");
		assertThat(sessions.of(7L).noProgress()).isZero();
	}

	@Test
	void jAiFiniTapePendantLesBoutonsNeFermePas() {
		service.creer("jeton");
		service.repondre("jeton", "Je veux un jeu.");

		Ouvert reste = service.repondre("jeton", "j'ai fini").open();

		assertThat(reste.step()).isEqualTo("verif");
		assertThat(reste.question()).isEqualTo(MenerProjetService.QUESTION_CONFIRM);
	}

	@Test
	void uneReponseVideMonteLeCompteurSansAppeler() {
		service.creer("jeton");

		service.repondre("jeton", "   ");

		assertThat(sessions.of(7L).noProgress()).isEqualTo(1);
		assertThat(sessions.of(7L).step()).isEqualTo("idee");
		verify(guide, never()).demander(any(), any());
	}

	@Test
	void leDixiemeVidePoseLaQuestionDInteretEtNonReprend() {
		service.creer("jeton");
		for (int fois = 0; fois < 10; fois++) {
			service.repondre("jeton", " ");
		}

		Ouvert interet = service.lire("jeton").open();
		assertThat(interet.question()).isEqualTo(MenerProjetService.QUESTION_INTERET);
		assertThat(interet.step()).isEqualTo("interet");

		Ouvert repris = service.repondre("jeton", " non ").open();
		assertThat(repris.step()).isEqualTo("idee");
		assertThat(repris.question()).isEqualTo(MenerProjetService.QUESTION_IDEE);
		assertThat(sessions.of(7L).noProgress()).isZero();
	}

	@Test
	void ouiSurLInteretLasseEtUnAutreTexteReste() {
		service.creer("jeton");
		for (int fois = 0; fois < 10; fois++) {
			service.repondre("jeton", " ");
		}

		Ouvert reste = service.repondre("jeton", "oui merci").open();
		assertThat(reste.step()).isEqualTo("interet");

		ProjetVue clos = service.repondre("jeton", "OUI");
		assertThat(clos.open()).isNull();
		assertThat(sessions.of(7L).state()).isEqualTo("lasse");
		assertThat(sessions.findOpen(7L)).isEmpty();
	}

	@Test
	void uneEnveloppeCasseeNeGardeRienEtLeMemeTexteRappelle() {
		when(guide.demander(eq("project-dialogue"), any()))
				.thenReturn(new ReponseIa("openai", "m", "bonjour", null));
		service.creer("jeton");

		service.repondre("jeton", "Je veux un jeu.");
		service.repondre("jeton", "Je veux un jeu.");

		assertThat(sessions.of(7L).step()).isEqualTo("idee");
		assertThat(sessions.of(7L).idea()).isEmpty();
		assertThat(sessions.of(7L).noProgress()).isZero();
		verify(guide, times(2)).demander(eq("project-dialogue"), any());
	}

	@Test
	void leHorsSujetReposeLIdeeEtLeDangereuxNeDonnePasDEtapes() {
		when(guide.demander(eq("project-dialogue"), any()))
				.thenReturn(new ReponseIa("openai", "m", "TEXTE: Autre idée.\nMARQUE: hors-sujet", null));
		service.creer("jeton");

		Ouvert hors = service.repondre("jeton", "Le foot").open();
		assertThat(hors.step()).isEqualTo("idee");
		assertThat(hors.question()).isEqualTo(MenerProjetService.QUESTION_IDEE);
		assertThat(sessions.of(7L).noProgress()).isEqualTo(1);

		when(guide.demander(eq("project-dialogue"), any()))
				.thenReturn(new ReponseIa("openai", "m", "TEXTE: Dis-moi un autre projet.\nMARQUE: dangereux", null));
		Ouvert danger = service.repondre("jeton", "une arme").open();
		assertThat(danger.step()).isEqualTo("idee");
		assertThat(danger.question()).isEqualTo("Dis-moi un autre projet.");
		assertThat(danger.choices()).isEmpty();
		assertThat(danger.question()).doesNotContain("étapes");
		assertThat(sessions.of(7L).idea()).isEmpty();
	}

	@Test
	void laMemeReponseNeRappellePasLeModele() {
		when(guide.demander(eq("project-dialogue"), any()))
				.thenReturn(new ReponseIa("openai", "m", "TEXTE: Autre idée.\nMARQUE: hors-sujet", null));
		service.creer("jeton");

		service.repondre("jeton", "Nimporte");
		service.repondre("jeton", "  nimporte ");

		verify(guide, times(1)).demander(eq("project-dialogue"), any());
		assertThat(sessions.of(7L).noProgress()).isEqualTo(2);
	}

	@Test
	void dixNonOuvrentLesChoixSansQuestionDInteret() {
		service.creer("jeton");
		service.repondre("jeton", "Je veux un jeu.");
		for (int fois = 0; fois < 9; fois++) {
			service.repondre("jeton", "non");
			service.repondre("jeton", "précision " + fois);
		}

		Ouvert choix = service.repondre("jeton", "non").open();

		assertThat(choix.step()).isEqualTo("choix");
		assertThat(choix.question()).isEqualTo("Où ?");
		assertThat(choix.question()).isNotEqualTo(MenerProjetService.QUESTION_INTERET);
	}

	@Test
	void aQuinzeAnsSixVidesSuffisent() {
		when(fiches.find(7L)).thenReturn(Optional.of(fiche(15)));
		service.creer("jeton");
		for (int fois = 0; fois < 6; fois++) {
			service.repondre("jeton", " ");
		}

		assertThat(service.lire("jeton").open().step()).isEqualTo("interet");
	}

	@Test
	void unBesoinInactifNeChangePasLEtape() {
		when(guide.demander(eq("project-dialogue"), any()))
				.thenThrow(new BesoinIaException("Ce besoin est inactif."));
		service.creer("jeton");

		assertThatThrownBy(() -> service.repondre("jeton", "Je veux un jeu."))
				.isInstanceOf(AuthDomainException.class)
				.hasMessage("Ce besoin est inactif.");
		assertThat(sessions.of(7L).step()).isEqualTo("idee");
		assertThat(sessions.of(7L).idea()).isEmpty();
	}

	private void ouvrirLesChoix() {
		service.creer("jeton");
		service.repondre("jeton", "Je veux un jeu.");
		service.repondre("jeton", "oui");
	}

	@SuppressWarnings("unchecked")
	private static ArgumentCaptor<List<MessageIa>> captor() {
		return ArgumentCaptor.forClass(List.class);
	}

	private static Fiche fiche(int age) {
		return new Fiche(age, CREATED, true, true, false, false);
	}

	private static final class MemorySessions implements ProjetSessionPort {

		private final Map<Long, Session> rows = new HashMap<>();

		private long next = 1;

		@Override
		public Optional<Session> findOpen(long childId) {
			Session session = rows.get(childId);
			if (session == null || !"ouvert".equals(session.state())) {
				return Optional.empty();
			}
			return Optional.of(session);
		}

		@Override
		public Session create(long childId, String question) {
			Session session = new Session(next++, childId, "ouvert", "idee", question, "libre");
			rows.put(childId, session);
			return session;
		}

		@Override
		public void save(Session session) {
			rows.put(session.childId(), session);
		}

		Session of(long childId) {
			return rows.get(childId);
		}
	}
}
