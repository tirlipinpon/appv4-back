package com.appv4.auth.infrastructure.adapter.in.web;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.appv4.auth.application.port.out.JwtTokenDecoder.AuthenticatedUser;
import com.appv4.auth.application.service.SchoolCatalogSearchService;
import com.appv4.auth.application.service.SchoolCatalogSearchService.AddressMatch;
import com.appv4.auth.application.service.SchoolCatalogSearchService.AddressMatchStatus;
import com.appv4.auth.application.service.SchoolCatalogSearchService.AddressQuery;
import com.appv4.auth.application.service.SchoolCatalogSearchService.SchoolCountries;
import com.appv4.auth.application.service.SchoolCatalogSearchService.SchoolOption;
import com.appv4.auth.application.service.SchoolCatalogSearchService.SchoolPage;
import com.appv4.configuration.OpenApiConfiguration;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;

/**
 * Catalogue École pour les sélecteurs parent ({@code /parent/enfants}) et professeur ({@code /teacher/ecoles}).
 *
 * <p><b>Business :</b> l'adulte choisit un pays de l'annuaire, puis trouve une École par son nom ou par
 * son adresse. Il enregistre ensuite un {@code schoolId} sur les endpoints enfant / profil, jamais un nom libre.
 * <p><b>Technique :</b> lecture seule. Le nom ne passe jamais par Google ; l'adresse passe par la
 * validation Google côté back (clé hors navigateur).
 * <p><b>Métier / flow hexa :</b> adapter <i>in</i> web → {@link SchoolCatalogSearchService} → ports out
 * annuaire et validation d'adresse. Rôle parent ou teacher exigé (403 sinon, 401 sans jeton).
 */
@RestController
@RequestMapping("/api/int/schools")
@SecurityRequirement(name = OpenApiConfiguration.BEARER_JWT)
public class SchoolCatalogController {
	private final SchoolCatalogSearchService search;

	public SchoolCatalogController(SchoolCatalogSearchService search) {
		this.search = search;
	}

	@GetMapping
	@Operation(operationId = "searchSchools", summary = "Search the school directory",
			description = "Case and accent insensitive match on the name, within one country. Never calls Google.")
	@ApiResponse(responseCode = "200", description = "Matching schools with street, postal code and city")
	@ApiResponse(responseCode = "403", description = "Token is neither in the parent nor the teacher space",
			content = @Content(schema = @Schema(implementation = AuthExceptionHandler.ErrorBody.class)))
	public SchoolPage search(@AuthenticationPrincipal AuthenticatedUser principal,
			@RequestParam(defaultValue = "") String country, @RequestParam(defaultValue = "") String query,
			@RequestParam(defaultValue = "0") long afterId,
			@Parameter(description = "Page size; the school picker asks for 8. Capped at 40.")
			@RequestParam(defaultValue = "40") int limit) {
		return search.search(CurrentAuth.require(principal).activeRole(), country, query, afterId, limit);
	}

	@GetMapping("/countries")
	@Operation(operationId = "listSchoolCountries", summary = "Countries present in the school directory",
			description = "Distinct countries of the directory, sorted by name. Empty when the directory is empty.")
	@ApiResponse(responseCode = "200", description = "Countries the picker can offer")
	@ApiResponse(responseCode = "403", description = "Token is neither in the parent nor the teacher space",
			content = @Content(schema = @Schema(implementation = AuthExceptionHandler.ErrorBody.class)))
	public SchoolCountries countries(@AuthenticationPrincipal AuthenticatedUser principal) {
		return search.countries(CurrentAuth.require(principal).activeRole());
	}

	@PostMapping("/address-matches")
	@Operation(operationId = "matchSchoolsByAddress", summary = "Find directory schools from a typed address",
			description = """
					Validates the address with Google on the server, then returns at most 8 schools of the chosen \
					country with the same postal code and city, on the same street (house number ignored). \
					NEEDS_CONFIRMATION: show `address` and call again with `confirmed: true`. \
					UNAVAILABLE: address validation cannot be used now; name search still works. \
					Never creates a school.""")
	@ApiResponse(responseCode = "200", description = "Validation outcome, normalised address and matching schools")
	@ApiResponse(responseCode = "400", description = "Missing country or address lines, or text too long",
			content = @Content(schema = @Schema(implementation = AuthExceptionHandler.ErrorBody.class)))
	@ApiResponse(responseCode = "403", description = "Token is neither in the parent nor the teacher space",
			content = @Content(schema = @Schema(implementation = AuthExceptionHandler.ErrorBody.class)))
	public SchoolAddressMatchResponse matchAddress(@AuthenticationPrincipal AuthenticatedUser principal,
			@Valid @RequestBody SchoolAddressMatchRequest request) {
		AddressMatch match = search.matchAddress(CurrentAuth.require(principal).activeRole(),
				new AddressQuery(request.country(), request.addressLines(), Boolean.TRUE.equals(request.confirmed())));
		SchoolNormalizedAddress address = match.address() == null ? null
				: new SchoolNormalizedAddress(match.address().formattedAddress(), match.address().street(),
						match.address().postalCode(), match.address().city(), match.address().regionCode());
		return new SchoolAddressMatchResponse(match.status(), address, match.schools());
	}

	@Schema(name = "SchoolAddressMatchRequest")
	public record SchoolAddressMatchRequest(
			@Schema(description = "Country chosen in the picker, one of listSchoolCountries",
					requiredMode = Schema.RequiredMode.REQUIRED)
			@NotBlank @Size(max = 80) String country,
			@Schema(description = "Address as typed, in envelope order", requiredMode = Schema.RequiredMode.REQUIRED)
			@NotEmpty @Size(max = 4) List<@NotBlank @Size(max = 200) String> addressLines,
			@Schema(description = "The adult accepted the normalised address returned with NEEDS_CONFIRMATION")
			Boolean confirmed) {
	}

	@Schema(name = "SchoolAddressMatchResponse")
	public record SchoolAddressMatchResponse(
			@Schema(requiredMode = Schema.RequiredMode.REQUIRED) AddressMatchStatus status,
			@Schema(description = "Normalised address; absent when UNAVAILABLE") SchoolNormalizedAddress address,
			@Schema(description = "At most 8 schools; empty unless RESOLVED with a match",
					requiredMode = Schema.RequiredMode.REQUIRED) List<SchoolOption> schools) {
	}

	@Schema(name = "SchoolNormalizedAddress")
	public record SchoolNormalizedAddress(
			@Schema(requiredMode = Schema.RequiredMode.REQUIRED) String formattedAddress,
			@Schema(description = "Street name without house number", requiredMode = Schema.RequiredMode.REQUIRED)
			String street,
			@Schema(requiredMode = Schema.RequiredMode.REQUIRED) String postalCode,
			@Schema(requiredMode = Schema.RequiredMode.REQUIRED) String city,
			@Schema(description = "CLDR region code returned by Google, e.g. BE",
					requiredMode = Schema.RequiredMode.REQUIRED) String regionCode) {
	}
}
