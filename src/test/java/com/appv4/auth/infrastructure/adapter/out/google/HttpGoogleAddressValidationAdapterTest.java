package com.appv4.auth.infrastructure.adapter.out.google;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import com.appv4.auth.application.port.out.AddressValidationPort.AddressValidationUnavailableException;
import com.appv4.auth.infrastructure.config.AddressValidationProperties;

class HttpGoogleAddressValidationAdapterTest {

	private static final String URI = "https://addressvalidation.googleapis.com/v1:validateAddress";

	private final RestClient.Builder builder = RestClient.builder();
	private final MockRestServiceServer google = MockRestServiceServer.bindTo(builder).build();

	@Test
	void sendsRegionAndLinesWithTheKeyInAHeaderAndReadsTheNormalisedAddress() {
		google.expect(requestTo(URI))
				.andExpect(method(HttpMethod.POST))
				.andExpect(header("X-Goog-Api-Key", "test-key"))
				.andExpect(content().json("""
						{"address":{"regionCode":"BE","addressLines":["Rue de l'Hôtel des Monnaies, 1060"]}}
						""", true))
				.andRespond(withSuccess("""
						{"result":{
						  "verdict":{"addressComplete":true,"hasInferredComponents":true,
						    "possibleNextAction":"CONFIRM"},
						  "address":{
						    "formattedAddress":"Rue de l'Hôtel des Monnaies, 1060 Saint-Gilles, Belgique",
						    "postalAddress":{"regionCode":"BE","postalCode":"1060","locality":"Saint-Gilles",
						      "addressLines":["Rue de l'Hôtel des Monnaies"]},
						    "addressComponents":[
						      {"componentName":{"text":"Rue de l'Hôtel des Monnaies","languageCode":"fr"},
						       "componentType":"route"},
						      {"componentName":{"text":"1060"},"componentType":"postal_code"}
						    ]}}}
						""", MediaType.APPLICATION_JSON));

		var address = adapter("test-key").validate("BE", List.of("Rue de l'Hôtel des Monnaies, 1060"));

		assertThat(address.regionCode()).isEqualTo("BE");
		assertThat(address.formattedAddress()).isEqualTo("Rue de l'Hôtel des Monnaies, 1060 Saint-Gilles, Belgique");
		assertThat(address.street()).isEqualTo("Rue de l'Hôtel des Monnaies");
		assertThat(address.postalCode()).isEqualTo("1060");
		assertThat(address.city()).isEqualTo("Saint-Gilles");
		assertThat(address.needsConfirmation()).isTrue();
		google.verify();
	}

	@Test
	void acceptVerdictNeedsNoConfirmation() {
		google.expect(requestTo(URI)).andRespond(withSuccess("""
				{"result":{"verdict":{"addressComplete":true,"possibleNextAction":"ACCEPT"},
				  "address":{"formattedAddress":"Avenue Hamoir 31, 1180 Uccle, Belgique",
				    "postalAddress":{"regionCode":"BE","postalCode":"1180","locality":"Uccle"},
				    "addressComponents":[{"componentName":{"text":"Avenue Hamoir"},"componentType":"route"}]}}}
				""", MediaType.APPLICATION_JSON));

		var address = adapter("test-key").validate("BE", List.of("Avenue Hamoir 31, 1180 Uccle"));

		assertThat(address.needsConfirmation()).isFalse();
		assertThat(address.street()).isEqualTo("Avenue Hamoir");
	}

	@Test
	void missingKeyIsUnavailableWithoutCallingGoogle() {
		assertThatThrownBy(() -> adapter("").validate("BE", List.of("Avenue Hamoir 31")))
				.isInstanceOf(AddressValidationUnavailableException.class);
		google.verify();
	}

	@Test
	void googleErrorIsUnavailableAndDoesNotLeakTheKey() {
		google.expect(requestTo(URI)).andRespond(withServerError());

		assertThatThrownBy(() -> adapter("secret-key").validate("BE", List.of("Avenue Hamoir 31")))
				.isInstanceOf(AddressValidationUnavailableException.class)
				.message().doesNotContain("secret-key");
	}

	private HttpGoogleAddressValidationAdapter adapter(String key) {
		var properties = new AddressValidationProperties();
		properties.setApiKey(key);
		return new HttpGoogleAddressValidationAdapter(properties, builder);
	}
}
