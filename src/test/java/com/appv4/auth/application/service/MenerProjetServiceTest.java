package com.appv4.auth.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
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
import com.appv4.auth.application.port.in.MenerProjetUseCase.Pack;
import com.appv4.auth.application.port.in.MenerProjetUseCase.ProjetVue;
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

class MenerProjetServiceTest {

	private static final Instant CREATED = Instant.parse("2026-12-01T10:00:00Z");

	private static final String REFORMULE = "TEXTE: Tu veux un jeu.\nMARQUE: avancee";

	private static final String QUESTION = """
			TEXTE: Où ?
			ATTENDU: choix
			MARQUE: avancee
			CHOIX: Dans un parc | À la maison
			AUTRE: oui""";

	private static final String PAQUET = """
			IDEE: Un jeu
			CHOIX: Dans un parc
			RESUME: Un jeu dans un parc.
			IMAGE: non""";

	private static final String PLAN = """
			PLAN: 1. Choisis un parc avec un adulte.
			2. Prépare les indices sur des papiers.
			3. Cache les indices dans le parc.
			4. Invite un ami à jouer.""";

	private static final String PAQUET_IMAGE = """
			IDEE: Un jeu
			CHOIX: Dans un parc
			RESUME: Un jeu dans un parc.
			IMAGE: oui
			PROPOSITION: Je peux dessiner ton jeu.""";

	private static final String WEBP_B64 = "UklGRiQAAABXRUJQVlA4IBgAAAAwAQCdASoBAAEAAwA0JaQAA3AA/vuUAAA=";

	private final ProjetOffreUseCase offre = mock(ProjetOffreUseCase.class);

	private final ChildSessionTokenPort tokens = mock(ChildSessionTokenPort.class);

	private final ProjetFichePort fiches = mock(ProjetFichePort.class);

	private final DemanderBesoinUseCase guide = mock(DemanderBesoinUseCase.class);

	private final ChildProgressPort progress = mock(ChildProgressPort.class);

	private final MemorySessions sessions = new MemorySessions();

	private final MemoryImages images = new MemoryImages();

	private final MemoryMessages messages = new MemoryMessages();

	private MenerProjetService service;

	@BeforeEach
	void enfantDeNeufAnsAvecOffre() {
		service = new MenerProjetService(offre, tokens, fiches, sessions, guide, progress, images, messages);
		when(tokens.read("jeton")).thenReturn(Optional.of(new ChildSessionTokenPort.ChildSession(7L)));
		when(offre.lireEnfant("jeton")).thenReturn(new ProjetLecture(true, true));
		when(fiches.find(7L)).thenReturn(Optional.of(fiche(9)));
		when(progress.findByChildId(7L)).thenReturn(Optional.empty());
		when(guide.demander(eq("project-dialogue"), any())).thenAnswer(invocation -> {
			List<MessageIa> messages = invocation.getArgument(1);
			String system = messages.get(0).texte();
			String dernier = messages.get(messages.size() - 1).texte();
			if (dernier.toLowerCase().contains("arme")) {
				return new ReponseIa("openai", "m", "TEXTE: Dis-moi un autre projet.\nMARQUE: dangereux", null);
			}
			if (system.contains("ETAPE: plan") || system.contains("PLAN:")) {
				return new ReponseIa("openai", "m", PLAN, null);
			}
			if (system.contains("resume")) {
				return new ReponseIa("openai", "m", PAQUET, null);
			}
			if (system.contains("reformulation")) {
				return new ReponseIa("openai", "m", REFORMULE, null);
			}
			return new ReponseIa("openai", "m", QUESTION, null);
		});
		when(guide.demander(eq("project-image"), any()))
				.thenReturn(new ReponseIa("openai", "m", "IMAGE: " + WEBP_B64, null));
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

		assertThat(service.lire("jeton")).isEqualTo(new ProjetVue(false, false, null, List.of()));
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
		assertThat(captor.getValue().get(0).texte())
				.startsWith("AGE: 9\nETAPE: reformulation\n")
				.contains("TEXTE:")
				.contains("MARQUE:");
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
	void ouiRecupereDesBoutonsApresUnChoixIncomplet() {
		when(guide.demander(eq("project-dialogue"), any())).thenAnswer(invocation -> {
			List<MessageIa> messages = invocation.getArgument(1);
			if (messages.get(0).texte().contains("reformulation")) {
				return new ReponseIa("openai", "m", REFORMULE, null);
			}
			boolean rappel = messages.stream().anyMatch(m -> m.texte().contains("Format invalide"));
			if (rappel) {
				return new ReponseIa("openai", "m", QUESTION, null);
			}
			return new ReponseIa("openai", "m", """
					TEXTE: Quelle taille ?
					ATTENDU: choix
					MARQUE: avancee
					AUTRE: oui""", null);
		});
		service.creer("jeton");
		service.repondre("jeton", "Je veux un jeu.");

		Ouvert choix = service.repondre("jeton", "oui").open();

		assertThat(choix.step()).isEqualTo("choix");
		assertThat(choix.attendu()).isEqualTo("choix");
		assertThat(choix.options()).containsExactly("Dans un parc", "À la maison");
	}

	@Test
	void ouiAvanceEnLibreSiLeModeleIgnoreLesChoix() {
		when(guide.demander(eq("project-dialogue"), any())).thenAnswer(invocation -> {
			List<MessageIa> messages = invocation.getArgument(1);
			if (messages.get(0).texte().contains("reformulation")) {
				return new ReponseIa("openai", "m", REFORMULE, null);
			}
			return new ReponseIa("openai", "m", """
					TEXTE: Quelle taille aura ta cabane ?
					ATTENDU: libre
					MARQUE: avancee""", null);
		});
		service.creer("jeton");
		service.repondre("jeton", "Je veux un jeu.");

		Ouvert choix = service.repondre("jeton", "oui").open();

		assertThat(choix.step()).isEqualTo("choix");
		assertThat(choix.question()).isEqualTo("Quelle taille aura ta cabane ?");
		assertThat(choix.attendu()).isEqualTo("libre");
		assertThat(choix.options()).isEmpty();
	}

	@Test
	void unChoixEstGardeEtLaQuestionSuivanteArrive() {
		ouvrirLesChoix();

		Ouvert suivant = service.repondre("jeton", "dans la forêt").open();

		assertThat(suivant.choices()).containsExactly("dans la forêt");
		assertThat(suivant.question()).isEqualTo("Où ?");
	}

	@Test
	void unTexteHorsBoutonEstGardeGraceAuChampLibre() {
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

		Ouvert suivant = service.repondre("jeton", "Sur la lune").open();

		assertThat(suivant.choices()).containsExactly("Sur la lune");
		assertThat(suivant.question()).isEqualTo("Où ?");
		assertThat(sessions.of(7L).autre()).isTrue();
	}

	@Test
	void leGuideRecoitLHistoriqueDesTours() {
		ouvrirLesChoix();
		clearInvocations(guide);
		when(guide.demander(eq("project-dialogue"), any())).thenReturn(
				new ReponseIa("openai", "m", QUESTION, null));

		service.repondre("jeton", "Dans un parc");

		ArgumentCaptor<List<MessageIa>> captor = captor();
		verify(guide).demander(eq("project-dialogue"), captor.capture());
		List<MessageIa> fil = captor.getValue();
		assertThat(fil).anyMatch(m -> "assistant".equals(m.role()) && "Où ?".equals(m.texte()));
		assertThat(fil).anyMatch(m -> "user".equals(m.role()) && "Dans un parc".equals(m.texte()));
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
	void ouiSurLInteretLasseAvecPaquetEtUnAutreTexteReste() {
		service.creer("jeton");
		for (int fois = 0; fois < 10; fois++) {
			service.repondre("jeton", " ");
		}

		Ouvert reste = service.repondre("jeton", "oui merci").open();
		assertThat(reste.step()).isEqualTo("interet");

		ProjetVue clos = service.repondre("jeton", "OUI");
		assertThat(clos.open()).isNull();
		assertThat(clos.closed()).hasSize(1);
		assertThat(clos.closed().get(0).state()).isEqualTo("lasse");
		assertThat(clos.closed().get(0).pack()).isEqualTo(
				new Pack("Un jeu", List.of("Dans un parc"), "Un jeu dans un parc.", false, ""));
		assertThat(clos.closed().get(0).images()).isEmpty();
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

	@Test
	void validerSansChoixEstRefuse() {
		ouvrirLesChoix();

		assertThatThrownBy(() -> service.repondre("jeton", "valider"))
				.isInstanceOf(AuthDomainException.class)
				.hasMessage(MenerProjetService.PAS_DE_CHOIX);
		assertThat(sessions.of(7L).step()).isEqualTo("choix");
	}

	@Test
	void validerGardeLePaquetEtTerminerProposeUnPlanPuisOkFinit() {
		ouvrirLesChoix();
		service.repondre("jeton", "Dans un parc");

		Ouvert resume = service.repondre("jeton", "valider").open();
		assertThat(resume.step()).isEqualTo("resume");
		assertThat(resume.pack()).isEqualTo(
				new Pack("Un jeu", List.of("Dans un parc"), "Un jeu dans un parc.", false, ""));
		assertThat(resume.question()).isEqualTo("Un jeu dans un parc.");

		Ouvert plan = service.repondre("jeton", "terminer").open();
		assertThat(plan.step()).isEqualTo("plan");
		assertThat(plan.attendu()).isEqualTo("ok");
		assertThat(plan.question()).contains("Prépare les indices");
		assertThat(plan.pack().resume()).contains("Prépare les indices");

		ProjetVue fini = service.repondre("jeton", "ok");
		assertThat(fini.open()).isNull();
		assertThat(fini.closed()).hasSize(1);
		assertThat(fini.closed().get(0).state()).isEqualTo("fini");
		assertThat(fini.closed().get(0).pack().resume()).contains("Prépare les indices");

		ProjetVue relu = service.lire("jeton");
		assertThat(relu.closed().get(0).pack().resume()).contains("Prépare les indices");
		verify(guide, times(5)).demander(eq("project-dialogue"), any());
	}

	@Test
	void leGuideRecoitLHistoriqueQuandIlPrepareLePlan() {
		ouvrirLesChoix();
		service.repondre("jeton", "Dans un parc");
		service.repondre("jeton", "valider");
		clearInvocations(guide);
		when(guide.demander(eq("project-dialogue"), any())).thenReturn(new ReponseIa("openai", "m", PLAN, null));

		service.repondre("jeton", "terminer");

		ArgumentCaptor<List<MessageIa>> captor = captor();
		verify(guide).demander(eq("project-dialogue"), captor.capture());
		assertThat(captor.getValue().get(0).texte()).contains("ETAPE: plan");
		assertThat(captor.getValue()).anyMatch(m -> "user".equals(m.role()) && "Dans un parc".equals(m.texte()));
	}

	@Test
	void unPaquetIncompletUtiliseIdeeEtChoixDejaGardees() {
		ouvrirLesChoix();
		service.repondre("jeton", "Dans un parc");
		when(guide.demander(eq("project-dialogue"), any())).thenAnswer(invocation -> {
			List<MessageIa> messages = invocation.getArgument(1);
			if (messages.get(0).texte().contains("resume")) {
				return new ReponseIa("openai", "m", "RESUME: Un jeu dans un parc.\nIMAGE: non", null);
			}
			return new ReponseIa("openai", "m", QUESTION, null);
		});

		Ouvert resume = service.repondre("jeton", "valider").open();

		assertThat(resume.step()).isEqualTo("resume");
		assertThat(resume.pack()).isNotNull();
		assertThat(resume.pack().resume()).isEqualTo("Un jeu dans un parc.");
		assertThat(sessions.of(7L).hasPack()).isTrue();
	}

	@Test
	void revenirAuChoixPuisTerminer() {
		ouvrirLesChoix();
		service.repondre("jeton", "Dans un parc");
		service.repondre("jeton", "valider");

		Ouvert repris = service.repondre("jeton", "revenir").open();
		assertThat(repris.step()).isEqualTo("choix");
		assertThat(repris.pack()).isNull();

		service.repondre("jeton", "À la maison");
		service.repondre("jeton", "valider");
		service.repondre("jeton", "terminer");
		ProjetVue fini = service.repondre("jeton", "ok");
		assertThat(fini.closed().get(0).state()).isEqualTo("fini");
	}

	@Test
	void jAiFiniSurLeResumeNeFermePas() {
		ouvrirLesChoix();
		service.repondre("jeton", "Dans un parc");
		service.repondre("jeton", "valider");

		Ouvert reste = service.repondre("jeton", "j'ai fini").open();

		assertThat(reste.step()).isEqualTo("resume");
		assertThat(sessions.of(7L).state()).isEqualTo("ouvert");
	}

	@Test
	void imageOuiProposeSansAppelerLeModeleImage() {
		paquetAvecImage();
		ouvrirLesChoix();
		service.repondre("jeton", "Dans un parc");

		Ouvert image = service.repondre("jeton", "valider").open();

		assertThat(image.step()).isEqualTo("image");
		assertThat(image.question()).isEqualTo("Je peux dessiner ton jeu.");
		assertThat(image.attendu()).isEqualTo("creer-passer");
		verify(guide, never()).demander(eq("project-image"), any());
	}

	@Test
	void creerGardeUnWebpEtPasserProposeUnPlanPuisOkFinit() {
		paquetAvecImage();
		ouvrirLesChoix();
		service.repondre("jeton", "Dans un parc");
		service.repondre("jeton", "valider");

		Ouvert apresCreer = service.repondre("jeton", "creer").open();
		assertThat(apresCreer.step()).isEqualTo("plan");
		assertThat(apresCreer.images()).containsExactly(WEBP_B64);
		verify(guide).demander(eq("project-image"), any());
		ProjetVue fini = service.repondre("jeton", "ok");
		assertThat(fini.open()).isNull();
		assertThat(fini.closed().get(0).state()).isEqualTo("fini");
		assertThat(fini.closed().get(0).images()).containsExactly(WEBP_B64);
		assertThat(fini.closed().get(0).pack().resume()).contains("Prépare les indices");

		sessions.clear();
		images.clear();
		messages.clear();
		ouvrirLesChoix();
		service.repondre("jeton", "Dans un parc");
		service.repondre("jeton", "valider");
		Ouvert apresPasser = service.repondre("jeton", "passer").open();
		assertThat(apresPasser.step()).isEqualTo("plan");
		assertThat(apresPasser.images()).isEmpty();
		ProjetVue passe = service.repondre("jeton", "ok");
		assertThat(passe.closed().get(0).images()).isEmpty();
		verify(guide, times(1)).demander(eq("project-image"), any());
	}

	@Test
	void unRefusGardeLeMessageSansBaisserLeQuota() {
		paquetAvecImage();
		when(guide.demander(eq("project-image"), any()))
				.thenReturn(new ReponseIa("openai", "m", "REFUS: Trop bizarre.", null));
		ouvrirLesChoix();
		service.repondre("jeton", "Dans un parc");
		service.repondre("jeton", "valider");

		Ouvert reste = service.repondre("jeton", "creer").open();

		assertThat(reste.step()).isEqualTo("image");
		assertThat(reste.messages()).containsExactly("Trop bizarre.");
		assertThat(images.count(reste.id())).isZero();
	}

	@Test
	void sansQuotaLaPropositionNApparaitPas() {
		paquetAvecImage();
		ouvrirLesChoix();
		service.repondre("jeton", "Dans un parc");
		long id = sessions.of(7L).id();
		images.save(id, Base64.getDecoder().decode(WEBP_B64));

		Ouvert resume = service.repondre("jeton", "valider").open();

		assertThat(resume.step()).isEqualTo("resume");
		assertThat(resume.notice()).isEqualTo(MenerProjetService.QUOTA_MESSAGE);
		verify(guide, never()).demander(eq("project-image"), any());
	}

	@Test
	void xpCinquanteAutoriseUneDeuxiemeImage() {
		paquetAvecImage();
		when(progress.findByChildId(7L)).thenReturn(Optional.of(
				new ChildProgressPort.StoredProgress(7L, 50, 0, null, null, "0000000")));
		ouvrirLesChoix();
		service.repondre("jeton", "Dans un parc");
		long id = sessions.of(7L).id();
		images.save(id, Base64.getDecoder().decode(WEBP_B64));

		Ouvert image = service.repondre("jeton", "valider").open();

		assertThat(image.step()).isEqualTo("image");
		assertThat(image.notice()).isNull();
	}

	private void paquetAvecImage() {
		when(guide.demander(eq("project-dialogue"), any())).thenAnswer(invocation -> {
			List<MessageIa> messages = invocation.getArgument(1);
			String system = messages.get(0).texte();
			if (system.contains("ETAPE: plan") || system.contains("PLAN:")) {
				return new ReponseIa("openai", "m", PLAN, null);
			}
			if (system.contains("resume")) {
				return new ReponseIa("openai", "m", PAQUET_IMAGE, null);
			}
			if (system.contains("reformulation")) {
				return new ReponseIa("openai", "m", REFORMULE, null);
			}
			return new ReponseIa("openai", "m", QUESTION, null);
		});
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

		Session of(long childId) {
			return rows.stream()
					.filter(session -> session.childId() == childId)
					.reduce((first, second) -> second)
					.orElseThrow();
		}

		void clear() {
			rows.clear();
			next = 1;
		}
	}

	private static final class MemoryImages implements ProjetImagePort {

		private final Map<Long, List<byte[]>> rows = new HashMap<>();

		@Override
		public int count(long projectId) {
			return rows.getOrDefault(projectId, List.of()).size();
		}

		@Override
		public void save(long projectId, byte[] webp) {
			rows.computeIfAbsent(projectId, key -> new ArrayList<>()).add(webp);
		}

		@Override
		public List<byte[]> list(long projectId) {
			return List.copyOf(rows.getOrDefault(projectId, List.of()));
		}

		void clear() {
			rows.clear();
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

		void clear() {
			rows.clear();
		}
	}
}
