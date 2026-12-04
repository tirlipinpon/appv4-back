package com.appv4.auth.application.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.transaction.annotation.Transactional;

import com.appv4.ai.application.MessageIa;
import com.appv4.ai.application.ReponseIa;
import com.appv4.ai.application.port.in.DemanderBesoinUseCase;
import com.appv4.auth.application.exception.AuthDomainException;
import com.appv4.auth.application.exception.AuthErrorCode;
import com.appv4.auth.application.port.in.ReadChildAnalyseUseCase;
import com.appv4.auth.application.port.in.TeacherStudentsUseCase;
import com.appv4.auth.application.port.out.ChildAnalyseCachePort;
import com.appv4.auth.application.port.out.ChildAnalyseCachePort.StoredAnalyse;
import com.appv4.auth.application.port.out.ChildPort;
import com.appv4.auth.application.port.out.ChildQuestionAttemptPort;
import com.appv4.auth.application.port.out.ChildQuestionAttemptPort.LectureEssai;
import com.appv4.auth.application.service.question.QuestionFormRegistry;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * Lecture de l'Analyse forces / faiblesses (BACK-39, BACK-95).
 *
 * <p><b>Business :</b> parent ou professeur choisit une fenêtre ; stats par matière + phrases IA.
 * <p><b>Technique :</b> compteurs depuis les essais ; cache uniquement des phrases IA.
 * <p><b>Métier / flow :</b> controllers insights → ce service → essais + cache + {@link DemanderBesoinUseCase}.
 */
public class ReadChildAnalyseService implements ReadChildAnalyseUseCase {

	static final String BESOIN = "child-strengths-weaknesses";
	static final Duration DAYS_7 = Duration.ofHours(7 * 24);
	static final Duration DAYS_30 = Duration.ofHours(30 * 24);
	static final String UNKNOWN_SUBJECT = "Matière inconnue";

	private static final ObjectMapper JSON = new ObjectMapper();
	private static final List<String> ORDER = List.of(WINDOW_7, WINDOW_30, WINDOW_ALL);

	private final ChildPort children;
	private final ChildQuestionAttemptPort attempts;
	private final ChildAnalyseCachePort cache;
	private final DemanderBesoinUseCase guide;
	private final TeacherStudentsUseCase students;
	private final QuestionFormRegistry forms;
	private final Clock clock;

	public ReadChildAnalyseService(
			ChildPort children,
			ChildQuestionAttemptPort attempts,
			ChildAnalyseCachePort cache,
			DemanderBesoinUseCase guide,
			TeacherStudentsUseCase students,
			QuestionFormRegistry forms,
			Clock clock) {
		this.children = children;
		this.attempts = attempts;
		this.cache = cache;
		this.guide = guide;
		this.students = students;
		this.forms = forms;
		this.clock = clock;
	}

	@Override
	@Transactional
	public ChildAnalyseRead readParent(long parentUserId, String activeRole, long childId, String window) {
		if (!ActiveRoles.PARENT.equals(activeRole)) {
			throw new AuthDomainException(AuthErrorCode.FORBIDDEN, SpaceAccess.DENIED);
		}
		children.findOwned(parentUserId, childId)
				.orElseThrow(() -> new AuthDomainException(AuthErrorCode.NOT_FOUND, ParentChildrenService.CHILD_UNKNOWN));
		return read(childId, window);
	}

	@Override
	@Transactional
	public ChildAnalyseRead readTeacher(long teacherUserId, String activeRole, long childId, String window) {
		students.requireInClass(teacherUserId, activeRole, childId);
		return read(childId, window);
	}

	private ChildAnalyseRead read(long childId, String window) {
		Instant now = clock.instant();
		List<LectureEssai> essais = attempts.lectureEssais(childId);
		if (essais == null) {
			essais = List.of();
		}
		List<WindowOption> available = availableWindows(essais, now);
		if (available.isEmpty()) {
			return new ChildAnalyseRead(List.of(), null, null);
		}
		String selected = resolveWindow(window, available);
		List<LectureEssai> inWindow = filterWindow(essais, selected, now);
		if (inWindow.isEmpty()) {
			return new ChildAnalyseRead(available, selected, null);
		}
		Instant watermark = newest(inWindow);
		Optional<StoredAnalyse> cached = cache.find(childId, selected);
		IaPhrases phrases;
		if (cached.isPresent() && !stale(cached.get(), watermark)) {
			phrases = parsePhrases(cached.get().payloadJson());
		} else {
			phrases = askOrFallback(inWindow, selected, cached, childId, watermark);
		}
		AnalyseBody body = buildBody(inWindow, phrases);
		return new ChildAnalyseRead(available, selected, emptyToNull(body));
	}

	private IaPhrases askOrFallback(
			List<LectureEssai> inWindow,
			String selected,
			Optional<StoredAnalyse> cached,
			long childId,
			Instant watermark) {
		try {
			ReponseIa reponse = guide.demander(BESOIN, List.of(new MessageIa("user", resume(inWindow, selected))));
			IaPhrases phrases = parsePhrases(reponse == null ? null : reponse.texte());
			if (phrases.isEmpty()) {
				return cached.map(row -> parsePhrases(row.payloadJson())).orElse(IaPhrases.EMPTY);
			}
			cache.save(new StoredAnalyse(childId, selected, toJson(phrases), watermark));
			return phrases;
		} catch (RuntimeException ex) {
			return cached.map(row -> parsePhrases(row.payloadJson())).orElse(IaPhrases.EMPTY);
		}
	}

	private static AnalyseBody emptyToNull(AnalyseBody body) {
		if (body == null || body.empty()) {
			return null;
		}
		return body;
	}

	private static boolean stale(StoredAnalyse row, Instant watermark) {
		if (watermark == null) {
			return false;
		}
		Instant mark = row.watermarkInstant();
		if (mark == null) {
			return true;
		}
		return watermark.isAfter(mark);
	}

	private static Instant newest(List<LectureEssai> essais) {
		Instant best = null;
		for (LectureEssai essai : essais) {
			if (essai.createdAt() == null) {
				continue;
			}
			if (best == null || essai.createdAt().isAfter(best)) {
				best = essai.createdAt();
			}
		}
		return best;
	}

	private List<WindowOption> availableWindows(List<LectureEssai> essais, Instant now) {
		List<WindowOption> out = new ArrayList<>();
		for (String code : ORDER) {
			if (!filterWindow(essais, code, now).isEmpty()) {
				out.add(new WindowOption(code, labelOf(code)));
			}
		}
		return out;
	}

	private static String resolveWindow(String requested, List<WindowOption> available) {
		if (requested != null) {
			for (WindowOption option : available) {
				if (option.code().equals(requested)) {
					return requested;
				}
			}
		}
		return available.get(0).code();
	}

	private static String labelOf(String code) {
		return switch (code) {
			case WINDOW_7 -> "7 jours";
			case WINDOW_30 -> "30 jours";
			case WINDOW_ALL -> "Tout l'historique";
			default -> code;
		};
	}

	private static List<LectureEssai> filterWindow(List<LectureEssai> essais, String code, Instant now) {
		Instant cut = switch (code) {
			case WINDOW_7 -> now.minus(DAYS_7);
			case WINDOW_30 -> now.minus(DAYS_30);
			case WINDOW_ALL -> null;
			default -> now.minus(DAYS_7);
		};
		List<LectureEssai> out = new ArrayList<>();
		for (LectureEssai essai : essais) {
			Instant at = essai.createdAt();
			if (at == null || at.isAfter(now)) {
				continue;
			}
			if (cut != null && !at.isAfter(cut)) {
				continue;
			}
			out.add(essai);
		}
		return out;
	}

	private String resume(List<LectureEssai> essais, String window) {
		StringBuilder sb = new StringBuilder();
		sb.append("Fenêtre ").append(labelOf(window)).append(". Essais par matière et forme :\n");
		for (AnalyseSubject subject : buildSubjects(essais, IaPhrases.EMPTY)) {
			sb.append("- ").append(subject.subjectLabel()).append(" : ")
					.append(subject.passedCount()).append(" réussites, ")
					.append(subject.failedCount()).append(" échecs (")
					.append(subject.successPercent()).append(" %)\n");
			for (AnalyseFormStat form : subject.forms()) {
				sb.append("  - ").append(form.formLabel()).append(" : ")
						.append(form.passedCount()).append(" réussites, ")
						.append(form.failedCount()).append(" échecs\n");
			}
		}
		return sb.toString();
	}

	AnalyseBody buildBody(List<LectureEssai> essais, IaPhrases phrases) {
		return new AnalyseBody(buildSubjects(essais, phrases));
	}

	private List<AnalyseSubject> buildSubjects(List<LectureEssai> essais, IaPhrases phrases) {
		Map<String, Map<String, int[]>> bySubject = new LinkedHashMap<>();
		for (LectureEssai essai : essais) {
			String subject = subjectOf(essai);
			String formLabel = formLabelOf(essai);
			Map<String, int[]> forms = bySubject.computeIfAbsent(subject, ignored -> new LinkedHashMap<>());
			int[] counts = forms.computeIfAbsent(formLabel, ignored -> new int[2]);
			if (essai.passed()) {
				counts[0]++;
			} else {
				counts[1]++;
			}
		}
		List<AnalyseSubject> out = new ArrayList<>();
		for (Map.Entry<String, Map<String, int[]>> subjectEntry : bySubject.entrySet()) {
			String label = subjectEntry.getKey();
			List<AnalyseFormStat> formStats = new ArrayList<>();
			int passed = 0;
			int failed = 0;
			for (Map.Entry<String, int[]> formEntry : subjectEntry.getValue().entrySet()) {
				int formPassed = formEntry.getValue()[0];
				int formFailed = formEntry.getValue()[1];
				passed += formPassed;
				failed += formFailed;
				formStats.add(new AnalyseFormStat(formEntry.getKey(), formPassed, formFailed));
			}
			out.add(new AnalyseSubject(
					label,
					successPercent(passed, failed),
					passed,
					failed,
					formStats,
					phrases.strengthsFor(label),
					phrases.weaknessesFor(label)));
		}
		return out;
	}

	private String formLabelOf(LectureEssai essai) {
		String form = essai.formCode() == null ? "?" : essai.formCode();
		String label = forms.knownLabel(form);
		return label == null ? form : label;
	}

	private static String subjectOf(LectureEssai essai) {
		String subject = essai.subjectLabel();
		if (subject == null || subject.isBlank()) {
			return UNKNOWN_SUBJECT;
		}
		return subject;
	}

	static int successPercent(int passed, int failed) {
		int total = passed + failed;
		if (total <= 0) {
			return 0;
		}
		return (int) Math.round(100.0 * passed / total);
	}

	static IaPhrases parsePhrases(String texte) {
		if (texte == null || texte.isBlank()) {
			return IaPhrases.EMPTY;
		}
		String trimmed = texte.trim();
		int start = trimmed.indexOf('{');
		int end = trimmed.lastIndexOf('}');
		if (start < 0 || end <= start) {
			return IaPhrases.EMPTY;
		}
		try {
			JsonNode root = JSON.readTree(trimmed.substring(start, end + 1));
			return new IaPhrases(points(root.get("strengths")), points(root.get("weaknesses")));
		} catch (Exception ex) {
			return IaPhrases.EMPTY;
		}
	}

	private static List<TaggedPhrase> points(JsonNode node) {
		if (node == null || !node.isArray()) {
			return List.of();
		}
		List<TaggedPhrase> out = new ArrayList<>();
		for (JsonNode item : node) {
			if (item == null || !item.isObject()) {
				continue;
			}
			String text = textOf(item, "text");
			if (text == null || text.isBlank()) {
				continue;
			}
			String subject = textOf(item, "subjectLabel");
			if (subject != null && subject.isBlank()) {
				subject = null;
			}
			out.add(new TaggedPhrase(text, subject));
		}
		return out;
	}

	private static String textOf(JsonNode node, String field) {
		JsonNode value = node.get(field);
		return value == null || value.isNull() ? null : value.asText();
	}

	private static String toJson(IaPhrases phrases) {
		try {
			Map<String, Object> root = new LinkedHashMap<>();
			root.put("strengths", phrases.strengths.stream().map(ReadChildAnalyseService::phraseMap).toList());
			root.put("weaknesses", phrases.weaknesses.stream().map(ReadChildAnalyseService::phraseMap).toList());
			return JSON.writeValueAsString(root);
		} catch (Exception ex) {
			return "{\"strengths\":[],\"weaknesses\":[]}";
		}
	}

	private static Map<String, String> phraseMap(TaggedPhrase phrase) {
		Map<String, String> map = new LinkedHashMap<>();
		map.put("text", phrase.text());
		if (phrase.subjectLabel() != null) {
			map.put("subjectLabel", phrase.subjectLabel());
		}
		return map;
	}

	record TaggedPhrase(String text, String subjectLabel) {
	}

	static final class IaPhrases {
		static final IaPhrases EMPTY = new IaPhrases(List.of(), List.of());

		private final List<TaggedPhrase> strengths;
		private final List<TaggedPhrase> weaknesses;

		IaPhrases(List<TaggedPhrase> strengths, List<TaggedPhrase> weaknesses) {
			this.strengths = strengths == null ? List.of() : List.copyOf(strengths);
			this.weaknesses = weaknesses == null ? List.of() : List.copyOf(weaknesses);
		}

		boolean isEmpty() {
			return strengths.isEmpty() && weaknesses.isEmpty();
		}

		List<AnalysePhrase> strengthsFor(String subject) {
			return filter(strengths, subject);
		}

		List<AnalysePhrase> weaknessesFor(String subject) {
			return filter(weaknesses, subject);
		}

		private static List<AnalysePhrase> filter(List<TaggedPhrase> source, String subject) {
			List<AnalysePhrase> out = new ArrayList<>();
			for (TaggedPhrase phrase : source) {
				if (subject.equals(phrase.subjectLabel())) {
					out.add(new AnalysePhrase(phrase.text()));
				}
			}
			return out;
		}
	}
}
