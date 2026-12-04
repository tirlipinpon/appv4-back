package com.appv4.auth.infrastructure.adapter.in.web;

import java.util.List;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.appv4.auth.application.port.in.SuggestAdminParentsUseCase;
import com.appv4.auth.application.port.in.SuggestAdminParentsUseCase.ParentSuggestion;
import com.appv4.auth.application.port.out.JwtTokenDecoder.AuthenticatedUser;
import com.appv4.configuration.OpenApiConfiguration;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * Autocomplétion des parents pour l'admin (BACK-63).
 *
 * <p><b>Business :</b> taper un morceau du nom affiché pour retrouver un parent avant un Blocage.
 * <p><b>Technique :</b> {@code GET /api/int/admin/parents/suggestions?query=}. Liste JSON bornée.
 * <p><b>Métier / flow :</b> filtre JWT → ce controller → {@link SuggestAdminParentsUseCase}.
 */
@RestController
@RequestMapping("/api/int/admin/parents/suggestions")
@Tag(name = "Admin — parents")
@SecurityRequirement(name = OpenApiConfiguration.BEARER_JWT)
public class AdminParentSuggestionController {

	private final SuggestAdminParentsUseCase suggestions;

	public AdminParentSuggestionController(SuggestAdminParentsUseCase suggestions) {
		this.suggestions = suggestions;
	}

	@GetMapping
	@Operation(
			operationId = "suggestAdminParents",
			summary = "Proposer des parents par nom affiché",
			description = "Recherche un fragment contigu du nom affiché, sans tenir compte de la casse, "
					+ "des accents ni des espaces en début et fin de saisie. L'email n'est pas recherché.")
	@ApiResponse(
			responseCode = "200",
			description = "Au plus 20 parents, par nom affiché croissant puis identifiant croissant. "
					+ "Une saisie vide, composée uniquement d'espaces ou sans correspondance renvoie [].",
			content = @Content(array = @ArraySchema(
					maxItems = 20,
					schema = @Schema(implementation = ParentSuggestionItem.class))))
	@ApiResponse(responseCode = "401", description = "Jeton absent ou invalide", content = @Content)
	@ApiResponse(
			responseCode = "403",
			description = "Réservé à l'admin",
			content = @Content(schema = @Schema(implementation = AuthExceptionHandler.ErrorBody.class)))
	public List<ParentSuggestionItem> suggest(
			@AuthenticationPrincipal AuthenticatedUser principal,
			@RequestParam(name = "query", required = false) String query) {
		AuthenticatedUser user = CurrentAuth.require(principal);
		return suggestions.suggest(user.userId(), query).stream()
				.map(AdminParentSuggestionController::toItem)
				.toList();
	}

	private static ParentSuggestionItem toItem(ParentSuggestion suggestion) {
		return new ParentSuggestionItem(
				suggestion.parentUserId(),
				suggestion.displayName(),
				suggestion.email());
	}

	@Schema(name = "AdminParentSuggestionItem")
	public record ParentSuggestionItem(
			@Schema(requiredMode = Schema.RequiredMode.REQUIRED) long parentUserId,
			@Schema(requiredMode = Schema.RequiredMode.REQUIRED) String displayName,
			@Schema(requiredMode = Schema.RequiredMode.REQUIRED) String email) {
	}
}
