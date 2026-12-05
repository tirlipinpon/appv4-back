package com.appv4.auth.infrastructure.adapter.out.google;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.appv4.auth.application.port.out.AddressValidationPort;
import com.appv4.auth.infrastructure.config.AddressValidationProperties;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * Appel HTTP à Google Address Validation {@code validateAddress} (BACK-96, ADR 0032).
 *
 * <p><b>Business :</b> l'adulte tape l'adresse de l'école ; Google la remet en forme (rue, code postal,
 * commune) et dit s'il a dû corriger ou deviner une partie. La clé reste sur le serveur.
 * <p><b>Technique :</b> {@code POST} JSON {@code {"address":{"regionCode","addressLines"}}}, clé dans
 * l'en-tête {@code X-Goog-Api-Key} (pas dans l'URL, donc pas dans les logs d'accès). Pas de
 * {@code enableUspsCass}. On lit {@code postalAddress} (CP, commune, région), le composant {@code route}
 * (rue sans numéro) et le {@code verdict}. Toute erreur HTTP, réseau ou réponse vide devient
 * {@link AddressValidationUnavailableException}, sans la clé ni l'adresse dans le message.
 * <p><b>Métier / flow hexa :</b> adapter <i>out</i> du port {@link AddressValidationPort}, appelé par
 * {@code SchoolCatalogSearchService} seulement sur la voie adresse. Ni Places ni Geocoding.
 */
public class HttpGoogleAddressValidationAdapter implements AddressValidationPort {

	private static final Logger LOG = LoggerFactory.getLogger(HttpGoogleAddressValidationAdapter.class);

	private final AddressValidationProperties properties;
	private final RestClient restClient;

	public HttpGoogleAddressValidationAdapter(AddressValidationProperties properties,
			RestClient.Builder restClientBuilder) {
		this.properties = properties;
		this.restClient = restClientBuilder.build();
	}

	@Override
	public ValidatedAddress validate(String regionCode, List<String> addressLines) {
		if (!properties.isConfigured()) {
			throw new AddressValidationUnavailableException(
					"Validation d'adresse non configurée (APPV4_GOOGLE_ADDRESS_VALIDATION_API_KEY)");
		}
		ValidateResponse response;
		try {
			response = restClient.post()
					.uri(properties.getUri())
					.header("X-Goog-Api-Key", properties.getApiKey())
					.contentType(MediaType.APPLICATION_JSON)
					.body(new ValidateRequest(new RequestAddress(regionCode, addressLines)))
					.retrieve()
					.body(ValidateResponse.class);
		} catch (RestClientException ex) {
			LOG.warn("Google Address Validation indisponible : {}", ex.getClass().getSimpleName());
			throw new AddressValidationUnavailableException("Validation d'adresse Google indisponible", ex);
		}
		if (response == null || response.result() == null || response.result().address() == null) {
			throw new AddressValidationUnavailableException("Réponse Google Address Validation vide");
		}
		return toValidated(response.result());
	}

	private static ValidatedAddress toValidated(Result result) {
		ResponseAddress address = result.address();
		PostalAddress postal = address.postalAddress() == null
				? new PostalAddress(null, null, null)
				: address.postalAddress();
		String street = address.addressComponents() == null ? "" : address.addressComponents().stream()
				.filter(component -> "route".equals(component.componentType()) && component.componentName() != null)
				.map(component -> component.componentName().text())
				.findFirst().orElse("");
		return new ValidatedAddress(postal.regionCode(), address.formattedAddress(), street, postal.postalCode(),
				postal.locality(), needsConfirmation(result.verdict()));
	}

	/**
	 * {@code possibleNextAction} est en preview chez Google : s'il manque, on retombe sur les drapeaux
	 * du verdict (composant deviné, remplacé, non confirmé, adresse incomplète).
	 */
	private static boolean needsConfirmation(Verdict verdict) {
		if (verdict == null) {
			return true;
		}
		if (verdict.possibleNextAction() != null && !verdict.possibleNextAction().isBlank()) {
			return !"ACCEPT".equals(verdict.possibleNextAction());
		}
		return Boolean.TRUE.equals(verdict.hasUnconfirmedComponents())
				|| Boolean.TRUE.equals(verdict.hasInferredComponents())
				|| Boolean.TRUE.equals(verdict.hasReplacedComponents())
				|| !Boolean.TRUE.equals(verdict.addressComplete());
	}

	private record ValidateRequest(RequestAddress address) {
	}

	private record RequestAddress(String regionCode, List<String> addressLines) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	private record ValidateResponse(Result result) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	private record Result(Verdict verdict, ResponseAddress address) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	private record Verdict(Boolean addressComplete, Boolean hasUnconfirmedComponents, Boolean hasInferredComponents,
			Boolean hasReplacedComponents, String possibleNextAction) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	private record ResponseAddress(String formattedAddress, PostalAddress postalAddress,
			List<AddressComponent> addressComponents) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	private record PostalAddress(String regionCode, String postalCode, String locality) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	private record AddressComponent(ComponentName componentName, String componentType) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	private record ComponentName(String text) {
	}
}
