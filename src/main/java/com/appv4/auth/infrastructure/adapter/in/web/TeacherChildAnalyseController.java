package com.appv4.auth.infrastructure.adapter.in.web;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.appv4.auth.application.port.in.ReadChildAnalyseUseCase;
import com.appv4.auth.application.port.out.JwtTokenDecoder.AuthenticatedUser;
import com.appv4.auth.infrastructure.adapter.in.web.ParentChildAnalyseController.ChildAnalyseResponse;
import com.appv4.configuration.OpenApiConfiguration;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * Lecture professeur de l'Analyse d'un élève (BACK-39).
 *
 * <p><b>Business :</b> même moteur que le parent, pour un élève de la classe.
 * <p><b>Technique :</b> {@code GET /api/int/teacher/students/{childId}/insights}.
 * <p><b>Métier / flow :</b> JWT → {@link ReadChildAnalyseUseCase#readTeacher}.
 */
@RestController
@RequestMapping("/api/int/teacher/students/{childId}/insights")
@Tag(name = "Professeur — élèves")
@SecurityRequirement(name = OpenApiConfiguration.BEARER_JWT)
public class TeacherChildAnalyseController {

	private final ReadChildAnalyseUseCase readChildAnalyseUseCase;

	public TeacherChildAnalyseController(ReadChildAnalyseUseCase readChildAnalyseUseCase) {
		this.readChildAnalyseUseCase = readChildAnalyseUseCase;
	}

	@GetMapping
	@Operation(operationId = "readTeacherStudentInsights", summary = "Lire l'analyse forces et faiblesses d'un élève")
	@ApiResponse(responseCode = "200", description = "Fenêtres disponibles et analyse éventuelle")
	@ApiResponse(
			responseCode = "403",
			description = "Le jeton n'est pas dans l'espace professeur",
			content = @Content(schema = @Schema(implementation = AuthExceptionHandler.ErrorBody.class)))
	@ApiResponse(
			responseCode = "404",
			description = "Cet élève n'est pas dans tes classes",
			content = @Content(schema = @Schema(implementation = AuthExceptionHandler.ErrorBody.class)))
	public ResponseEntity<ChildAnalyseResponse> read(
			@AuthenticationPrincipal AuthenticatedUser principal,
			@PathVariable long childId,
			@RequestParam(required = false) String window) {
		AuthenticatedUser user = CurrentAuth.require(principal);
		return ResponseEntity.ok(ParentChildAnalyseController.toResponse(
				readChildAnalyseUseCase.readTeacher(user.userId(), user.activeRole(), childId, window)));
	}
}
