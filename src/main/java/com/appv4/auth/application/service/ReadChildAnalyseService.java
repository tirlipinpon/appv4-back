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
 * Lecture de l'Analyse forces / faiblesses (BACK-39).
 *
 * <p><b>Business :</b> parent ou professeur choisit une fenêtre ; l'IA résume réussites et échecs.
 * <p><b>Technique :</b> cache enfant+fenêtre ; besoin {@code child-strengths-weaknesses}.
 * <p><b>Métier / flow :</b> controllers insights → ce service → essais + cache + {@link DemanderBesoinUseCase}.
 */
public class ReadChildAnalyseService implements ReadChildAnalyseUseCase {

	static final String BESOIN = "child-strengths-weaknesses";
	static final Duration DAYS_7 = Duration.ofHours(7 * 24);
	static final Duration DAYS_30 = Duration.ofHours(30 * 24);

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
		if (cached.isPresent() && !stale(cached.get(), watermark)) {
			AnalyseBody body = parse(cached.get().payloadJson());
			return new ChildAnalyseRead(available, selected, emptyToNull(body));
		}
		try {
			ReponseIa reponse = guide.demander(BESOIN, List.of(new MessageIa("user", resume(inWindow, selected))));
			AnalyseBody body = parse(reponse == null ? null : reponse.texte());
			if (body == null || body.empty()) {
				return new ChildAnalyseRead(available, selected, fallback(cached));
			}
			String payload = toJson(body);
			cache.save(new StoredAnalyse(childId, selected, payload, watermark));
			return new ChildAnalyseRead(available, selected, body);
		} catch (RuntimeException ex) {
			return new ChildAnalyseRead(available, selected, fallback(cached));
		}
	}

	private static AnalyseBody fallback(Optional<StoredAnalyse> cached) {
		if (cached.isEmpty()) {
			return null;
		}
		return emptyToNull(parse(cached.get().payloadJson()));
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
		Map<String, int[]> buckets = new LinkedHashMap<>();
		for (LectureEssai essai : essais) {
			String subject = essai.subjectLabel();
			if (subject == null || subject.isBlank()) {
				subject = "Matière inconnue";
			}
			String form = essai.formCode() == null ? "?" : essai.formCode();
			String formLabel = forms.knownLabel(form);
			if (formLabel == null) {
				formLabel = form;
			}
			String key = subject + " / " + formLabel;
			int[] counts = buckets.computeIfAbsent(key, ignored -> new int[2]);
			if (essai.passed()) {
				counts[0]++;
			} else {
				counts[1]++;
			}
		}
		StringBuilder sb = new StringBuilder();
		sb.append("Fenêtre ").append(labelOf(window)).append(". Essais par matière et forme (réussis/ratés) :\n");
		for (Map.Entry<String, int[]> entry : buckets.entrySet()) {
			sb.append("- ")
					.append(entry.getKey())
					.append(": ")
					.append(entry.getValue()[0])
					.append("/")
					.append(entry.getValue()[1])
					.append('\n');
		}
		return sb.toString();
	}

	static AnalyseBody parse(String texte) {
		if (texte == null || texte.isBlank()) {
			return null;
		}
		String trimmed = texte.trim();
		int start = trimmed.indexOf('{');
		int end = trimmed.lastIndexOf('}');
		if (start < 0 || end <= start) {
			return null;
		}
		try {
			JsonNode root = JSON.readTree(trimmed.substring(start, end + 1));
			List<AnalysePoint> strengths = points(root.get("strengths"));
			List<AnalysePoint> weaknesses = points(root.get("weaknesses"));
			return new AnalyseBody(strengths, weaknesses);
		} catch (Exception ex) {
			return null;
		}
	}

	private static List<AnalysePoint> points(JsonNode node) {
		if (node == null || !node.isArray()) {
			return List.of();
		}
		List<AnalysePoint> out = new ArrayList<>();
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
			out.add(new AnalysePoint(text, subject));
		}
		return out;
	}

	private static String textOf(JsonNode node, String field) {
		JsonNode value = node.get(field);
		return value == null || value.isNull() ? null : value.asText();
	}

	private static String toJson(AnalyseBody body) {
		try {
			Map<String, Object> root = new LinkedHashMap<>();
			root.put("strengths", body.strengths().stream()
					.map(p -> Map.of(
							"text", p.text(),
							"subjectLabel", p.subjectLabel() == null ? "" : p.subjectLabel()))
					.toList());
			root.put("weaknesses", body.weaknesses().stream()
					.map(p -> {
						Map<String, String> m = new LinkedHashMap<>();
						m.put("text", p.text());
						if (p.subjectLabel() != null) {
							m.put("subjectLabel", p.subjectLabel());
						}
						return m;
					})
					.toList());
			return JSON.writeValueAsString(root);
		} catch (Exception ex) {
			return "{\"strengths\":[],\"weaknesses\":[]}";
		}
	}
}
