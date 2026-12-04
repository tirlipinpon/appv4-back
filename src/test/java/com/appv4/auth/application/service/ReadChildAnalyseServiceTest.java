package com.appv4.auth.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.appv4.ai.application.ReponseIa;
import com.appv4.ai.application.BesoinIaException;
import com.appv4.ai.application.port.in.DemanderBesoinUseCase;
import com.appv4.auth.application.exception.AuthDomainException;
import com.appv4.auth.application.port.in.ReadChildAnalyseUseCase.ChildAnalyseRead;
import com.appv4.auth.application.port.in.TeacherStudentsUseCase;
import com.appv4.auth.application.port.out.ChildAnalyseCachePort;
import com.appv4.auth.application.port.out.ChildAnalyseCachePort.StoredAnalyse;
import com.appv4.auth.application.port.out.ChildPort;
import com.appv4.auth.application.port.out.ChildPort.ChildSaved;
import com.appv4.auth.application.port.out.ChildQuestionAttemptPort;
import com.appv4.auth.application.port.out.ChildQuestionAttemptPort.LectureEssai;
import com.appv4.auth.application.service.question.QcmQuestionForm;
import com.appv4.auth.application.service.question.QuestionFormRegistry;

class ReadChildAnalyseServiceTest {

	private static final Instant NOW = ZonedDateTime
			.of(2026, 11, 22, 23, 30, 0, 0, ReadChildProgressService.PROGRESS_ZONE)
			.toInstant();

	private final ChildPort children = mock(ChildPort.class);
	private final ChildQuestionAttemptPort attempts = mock(ChildQuestionAttemptPort.class);
	private final ChildAnalyseCachePort cache = mock(ChildAnalyseCachePort.class);
	private final DemanderBesoinUseCase guide = mock(DemanderBesoinUseCase.class);
	private final TeacherStudentsUseCase students = mock(TeacherStudentsUseCase.class);
	private final List<LectureEssai> essais = new ArrayList<>();
	private final Map<String, StoredAnalyse> stored = new HashMap<>();
	private ReadChildAnalyseService service;

	@BeforeEach
	void setUp() {
		essais.clear();
		stored.clear();
		when(children.findOwned(1L, 7L)).thenReturn(Optional.of(child()));
		when(attempts.lectureEssais(7L)).thenAnswer(call -> List.copyOf(essais));
		when(cache.find(anyLong(), anyString())).thenAnswer(call -> {
			long childId = call.getArgument(0);
			String window = call.getArgument(1);
			return Optional.ofNullable(stored.get(childId + ":" + window));
		});
		doAnswer(call -> {
			StoredAnalyse row = call.getArgument(0);
			stored.put(row.childId() + ":" + row.windowCode(), row);
			return null;
		}).when(cache).save(any());
		service = new ReadChildAnalyseService(
				children,
				attempts,
				cache,
				guide,
				students,
				new QuestionFormRegistry(List.of(new QcmQuestionForm())),
				Clock.fixed(NOW, ZoneOffset.UTC));
	}

	@Test
	void sansEssaiAucuneFenetreNiAnalyse() {
		ChildAnalyseRead read = service.readParent(1L, "parent", 7L, null);

		assertThat(read.availableWindows()).isEmpty();
		assertThat(read.selectedWindow()).isNull();
		assertThat(read.analyse()).isNull();
		verify(guide, never()).demander(anyString(), any());
	}

	@Test
	void unAutreParentEstIntrouvable() {
		assertThatThrownBy(() -> service.readParent(2L, "parent", 7L, null))
				.isInstanceOf(AuthDomainException.class)
				.hasMessage(ParentChildrenService.CHILD_UNKNOWN);
	}

	@Test
	void unProfesseurSurLaRouteParentEstRefuse() {
		assertThatThrownBy(() -> service.readParent(1L, "teacher", 7L, null))
				.isInstanceOf(AuthDomainException.class)
				.hasMessage(SpaceAccess.DENIED);
	}

	@Test
	void unEssaiRecentOuvreLaFenetre7EtAppelleLeBesoin() {
		essais.add(new LectureEssai(NOW.minusSeconds(3600), true, "qcm", 80, true, "Maths"));
		String payload = "{\"strengths\":[{\"text\":\"QCM en hausse\","
				+ "\"subjectLabel\":\"Maths\"}],\"weaknesses\":[]}";
		when(guide.demander(eq("child-strengths-weaknesses"), any()))
				.thenAnswer(call -> {
					@SuppressWarnings("unchecked")
					List<com.appv4.ai.application.MessageIa> messages = call.getArgument(1);
					assertThat(messages.get(0).texte())
							.contains("Essais par matière et forme")
							.contains("Maths / Choix multiples");
					return new ReponseIa("openai", "gpt", payload, null);
				});

		ChildAnalyseRead read = service.readParent(1L, "parent", 7L, null);

		assertThat(read.availableWindows()).extracting(w -> w.code()).containsExactly("7", "30", "all");
		assertThat(read.selectedWindow()).isEqualTo("7");
		assertThat(read.analyse()).isNotNull();
		assertThat(read.analyse().strengths()).hasSize(1);
		assertThat(read.analyse().strengths().get(0).text()).isEqualTo("QCM en hausse");
		assertThat(read.analyse().strengths().get(0).subjectLabel()).isEqualTo("Maths");
		verify(guide).demander(eq("child-strengths-weaknesses"), any());
	}

	@Test
	void leCacheEviteUnSecondAppelSansNouvelEssai() {
		essais.add(new LectureEssai(NOW.minusSeconds(3600), true, "qcm"));
		String json = "{\"strengths\":[{\"text\":\"OK\"}],\"weaknesses\":[]}";
		stored.put("7:7", new StoredAnalyse(7L, "7", json, NOW.minusSeconds(3600)));

		ChildAnalyseRead read = service.readParent(1L, "parent", 7L, "7");

		assertThat(read.analyse().strengths().get(0).text()).isEqualTo("OK");
		verify(guide, never()).demander(anyString(), any());
	}

	@Test
	void unNouvelEssaiDansLaFenetreRecalcule() {
		Instant older = NOW.minusSeconds(7200);
		essais.add(new LectureEssai(older, true, "qcm"));
		essais.add(new LectureEssai(NOW.minusSeconds(60), false, "qcm"));
		String oldJson = "{\"strengths\":[{\"text\":\"Vieux\"}],\"weaknesses\":[]}";
		stored.put("7:7", new StoredAnalyse(7L, "7", oldJson, older));
		String fresh = "{\"strengths\":[],\"weaknesses\":[{\"text\":\"Nouveau raté\"}]}";
		when(guide.demander(eq("child-strengths-weaknesses"), any()))
				.thenReturn(new ReponseIa("openai", "gpt", fresh, null));

		ChildAnalyseRead read = service.readParent(1L, "parent", 7L, "7");

		assertThat(read.analyse().weaknesses().get(0).text()).isEqualTo("Nouveau raté");
		verify(guide).demander(eq("child-strengths-weaknesses"), any());
	}

	@Test
	void panneSansCacheLaisseAnalyseAbsente() {
		essais.add(new LectureEssai(NOW.minusSeconds(3600), true, "qcm"));
		when(guide.demander(eq("child-strengths-weaknesses"), any()))
				.thenThrow(new BesoinIaException("Ce besoin est inactif."));

		ChildAnalyseRead read = service.readParent(1L, "parent", 7L, "7");

		assertThat(read.selectedWindow()).isEqualTo("7");
		assertThat(read.analyse()).isNull();
	}

	@Test
	void panneAvecCacheRenvoieLeCache() {
		essais.add(new LectureEssai(NOW.minusSeconds(3600), true, "qcm"));
		String garde = "{\"strengths\":[{\"text\":\"Garde\"}],\"weaknesses\":[]}";
		Instant oldMark = NOW.minus(Duration.ofDays(2));
		stored.put("7:7", new StoredAnalyse(7L, "7", garde, oldMark));
		when(guide.demander(eq("child-strengths-weaknesses"), any()))
				.thenThrow(new BesoinIaException("panne"));

		ChildAnalyseRead read = service.readParent(1L, "parent", 7L, "7");

		assertThat(read.analyse().strengths().get(0).text()).isEqualTo("Garde");
	}

	@Test
	void teacherHorsClasseRefuse() {
		doThrow(new AuthDomainException(
				com.appv4.auth.application.exception.AuthErrorCode.NOT_FOUND,
				"Cet élève n'est pas dans ta classe."))
				.when(students)
				.requireInClass(9L, "teacher", 7L);

		assertThatThrownBy(() -> service.readTeacher(9L, "teacher", 7L, null))
				.isInstanceOf(AuthDomainException.class);
	}

	private static ChildSaved child() {
		return new ChildSaved(7L, 1L, "Akira", "Iris", "F", 8, "fr", "CE2", 1L, null, false, true);
	}
}
