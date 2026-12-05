package com.appv4.auth.infrastructure.adapter.in.web;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.appv4.auth.application.port.in.ReadChildAnalyseUseCase;
import com.appv4.auth.application.port.in.ReadChildAnalyseUseCase.AnalyseBody;
import com.appv4.auth.application.port.in.ReadChildAnalyseUseCase.AnalyseFormStat;
import com.appv4.auth.application.port.in.ReadChildAnalyseUseCase.AnalysePhrase;
import com.appv4.auth.application.port.in.ReadChildAnalyseUseCase.AnalyseSubject;
import com.appv4.auth.application.port.in.ReadChildAnalyseUseCase.ChildAnalyseRead;
import com.appv4.auth.application.port.in.ReadChildAnalyseUseCase.WindowOption;
import com.appv4.auth.application.port.out.JwtTokenDecoder.AuthenticatedUser;
import com.appv4.configuration.OpenApiConfiguration;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * Lecture parent de l'Analyse forces / faiblesses (BACK-39, BACK-95).
 *
 * <p><b>Business :</b> le parent choisit une fenêtre et lit matières, stats et phrases.
 * <p><b>Technique :</b> {@code GET /api/int/parent/children/{childId}/insights}.
 * <p><b>Métier / flow :</b> JWT → {@link ReadChildAnalyseUseCase#readParent}.
 */
@RestController
@RequestMapping("/api/int/parent/children/{childId}/insights")
@Tag(name = "Parent — suivi")
@SecurityRequirement(name = OpenApiConfiguration.BEARER_JWT)
public class ParentChildAnalyseController {

	private final ReadChildAnalyseUseCase readChildAnalyseUseCase;

	public ParentChildAnalyseController(ReadChildAnalyseUseCase readChildAnalyseUseCase) {
		this.readChildAnalyseUseCase = readChildAnalyseUseCase;
	}

	@GetMapping
	@Operation(operationId = "readParentChildInsights", summary = "Lire l'analyse forces et faiblesses d'un enfant")
	@ApiResponse(responseCode = "200", description = "Fenêtres disponibles et analyse éventuelle")
	@ApiResponse(
			responseCode = "403",
			description = "Le jeton n'est pas dans l'espace parent",
			content = @Content(schema = @Schema(implementation = AuthExceptionHandler.ErrorBody.class)))
	@ApiResponse(
			responseCode = "404",
			description = "Cet enfant est introuvable",
			content = @Content(schema = @Schema(implementation = AuthExceptionHandler.ErrorBody.class)))
	public ResponseEntity<ChildAnalyseResponse> read(
			@AuthenticationPrincipal AuthenticatedUser principal,
			@PathVariable long childId,
			@RequestParam(required = false) String window) {
		AuthenticatedUser user = CurrentAuth.require(principal);
		return ResponseEntity.ok(toResponse(
				readChildAnalyseUseCase.readParent(user.userId(), user.activeRole(), childId, window)));
	}

	static ChildAnalyseResponse toResponse(ChildAnalyseRead read) {
		AnalyseBody analyse = read.analyse();
		return new ChildAnalyseResponse(
				read.availableWindows().stream().map(ParentChildAnalyseController::toWindow).toList(),
				read.selectedWindow(),
				analyse == null ? null : toAnalyse(analyse));
	}

	private static WindowOptionResponse toWindow(WindowOption option) {
		return new WindowOptionResponse(option.code(), option.label());
	}

	private static AnalyseBodyResponse toAnalyse(AnalyseBody body) {
		return new AnalyseBodyResponse(
				body.subjects().stream().map(ParentChildAnalyseController::toSubject).toList());
	}

	private static AnalyseSubjectResponse toSubject(AnalyseSubject subject) {
		return new AnalyseSubjectResponse(
				subject.subjectLabel(),
				subject.successPercent(),
				subject.passedCount(),
				subject.failedCount(),
				subject.forms().stream().map(ParentChildAnalyseController::toForm).toList(),
				subject.strengths().stream().map(ParentChildAnalyseController::toPhrase).toList(),
				subject.weaknesses().stream().map(ParentChildAnalyseController::toPhrase).toList());
	}

	private static AnalyseFormStatResponse toForm(AnalyseFormStat form) {
		return new AnalyseFormStatResponse(form.formLabel(), form.passedCount(), form.failedCount());
	}

	private static AnalysePhraseResponse toPhrase(AnalysePhrase phrase) {
		return new AnalysePhraseResponse(phrase.text());
	}

	@Schema(name = "ChildAnalyseResponse")
	public record ChildAnalyseResponse(
			List<WindowOptionResponse> availableWindows,
			String selectedWindow,
			AnalyseBodyResponse analyse) {
	}

	@Schema(name = "WindowOptionResponse")
	public record WindowOptionResponse(String code, String label) {
	}

	@Schema(name = "AnalyseBodyResponse")
	public record AnalyseBodyResponse(List<AnalyseSubjectResponse> subjects) {
	}

	@Schema(name = "AnalyseSubjectResponse")
	public record AnalyseSubjectResponse(
			String subjectLabel,
			int successPercent,
			int passedCount,
			int failedCount,
			List<AnalyseFormStatResponse> forms,
			List<AnalysePhraseResponse> strengths,
			List<AnalysePhraseResponse> weaknesses) {
	}

	@Schema(name = "AnalyseFormStatResponse")
	public record AnalyseFormStatResponse(String formLabel, int passedCount, int failedCount) {
	}

	@Schema(name = "AnalysePhraseResponse")
	public record AnalysePhraseResponse(String text) {
	}
}
