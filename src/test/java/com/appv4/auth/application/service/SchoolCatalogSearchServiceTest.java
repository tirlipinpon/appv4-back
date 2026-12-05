package com.appv4.auth.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.appv4.auth.application.exception.AuthDomainException;
import com.appv4.auth.application.exception.AuthErrorCode;
import com.appv4.auth.application.port.out.AddressValidationPort;
import com.appv4.auth.application.port.out.AddressValidationPort.AddressValidationUnavailableException;
import com.appv4.auth.application.port.out.AddressValidationPort.ValidatedAddress;
import com.appv4.auth.application.port.out.SchoolCatalogPort;
import com.appv4.auth.application.port.out.SchoolCatalogPort.CatalogSchool;
import com.appv4.auth.application.service.SchoolCatalogSearchService.AddressMatchStatus;
import com.appv4.auth.application.service.SchoolCatalogSearchService.AddressQuery;
import com.appv4.auth.application.service.SchoolCatalogSearchService.SchoolOption;

class SchoolCatalogSearchServiceTest {

	private static final CatalogSchool NOUVELLE = new CatalogSchool(1, "Ecole Nouvelle", "Belgique",
			"Maternelle ordinaire, Primaire ordinaire", "1060", "Rue de l'Hôtel des Monnaies 128B", "Saint-Gilles");

	private final List<String> googleCalls = new ArrayList<>();

	@Test
	void nameSuggestionShowsStreetPostalCodeAndCityFromTheDirectory() {
		var service = service(catalog(NOUVELLE), googleMustNotBeCalled());

		var option = service.search("parent", "Belgique", "nouvelle", 0, 8).schools().get(0);

		assertThat(option.street()).isEqualTo("Rue de l'Hôtel des Monnaies 128B");
		assertThat(option.postalCode()).isEqualTo("1060");
		assertThat(option.city()).isEqualTo("Saint-Gilles");
	}

	@Test
	void pickerLimitOfEightStopsAtEightAndKeepsACursor() {
		CatalogSchool[] nine = new CatalogSchool[9];
		for (int i = 0; i < nine.length; i++) {
			nine[i] = new CatalogSchool(i + 1, "Ecole " + i, "Belgique", "Primaire ordinaire");
		}
		var page = service(catalog(nine), googleMustNotBeCalled()).search("teacher", "Belgique", "ecole", 0, 8);

		assertThat(page.schools()).hasSize(8);
		assertThat(page.nextCursor()).isEqualTo(8L);
	}

	@Test
	void countriesAreTheDistinctCountriesOfTheDirectorySortedByName() {
		var service = service(catalog(
				new CatalogSchool(1, "A", "France", "Primaire"),
				new CatalogSchool(2, "B", "Belgique", "Primaire"),
				new CatalogSchool(3, "C", "France", "Primaire")), googleMustNotBeCalled());

		assertThat(service.countries("parent").countries()).containsExactly("Belgique", "France");
		assertThat(service(catalog(), googleMustNotBeCalled()).countries("teacher").countries()).isEmpty();
	}

	@Test
	void countriesAreRefusedOutsideParentAndTeacherSpaces() {
		var service = service(catalog(NOUVELLE), googleMustNotBeCalled());

		assertThatThrownBy(() -> service.countries("admin"))
				.isInstanceOfSatisfying(AuthDomainException.class,
						ex -> assertThat(ex.getErrorCode()).isEqualTo(AuthErrorCode.FORBIDDEN));
	}

	@Test
	void countryWithoutGoogleRegionMappingMakesAddressValidationUnavailableWithoutCallingGoogle() {
		var service = service(catalog(NOUVELLE), googleMustNotBeCalled());

		var match = service.matchAddress("parent",
				new AddressQuery("Suisse", List.of("Rue du Rhône 1, 1204 Genève"), false));

		assertThat(match.status()).isEqualTo(AddressMatchStatus.UNAVAILABLE);
		assertThat(match.address()).isNull();
		assertThat(match.schools()).isEmpty();
		assertThat(googleCalls).isEmpty();
	}

	@Test
	void correctedAddressIsShownForConfirmationBeforeAnySchoolIsProposed() {
		var service = service(catalog(NOUVELLE), googleReturns(new ValidatedAddress("BE",
				"Rue de l'Hôtel des Monnaies, 1060 Saint-Gilles, Belgique", "Rue de l'Hôtel des Monnaies", "1060",
				"Saint-Gilles", true)));

		var match = service.matchAddress("parent",
				new AddressQuery("Belgique", List.of("rue hotel des monnaies 1060"), false));

		assertThat(match.status()).isEqualTo(AddressMatchStatus.NEEDS_CONFIRMATION);
		assertThat(match.address().formattedAddress())
				.isEqualTo("Rue de l'Hôtel des Monnaies, 1060 Saint-Gilles, Belgique");
		assertThat(match.address().postalCode()).isEqualTo("1060");
		assertThat(match.schools()).isEmpty();
		assertThat(googleCalls).containsExactly("BE");
	}

	@Test
	void confirmedStreetWithoutHouseNumberFindsTheSchoolWhoseDirectoryStreetHasOne() {
		var otherStreetSamePostalCode = new CatalogSchool(2, "Ecole du Parvis", "Belgique", "Primaire ordinaire",
				"1060", "Parvis de la Trinité 5", "Saint-Gilles");
		var service = service(catalog(NOUVELLE, otherStreetSamePostalCode), googleReturns(new ValidatedAddress("BE",
				"Rue de l'Hôtel des Monnaies, 1060 Saint-Gilles, Belgique", "Rue de l'Hôtel des Monnaies", "1060",
				"Saint-Gilles", true)));

		var match = service.matchAddress("teacher",
				new AddressQuery("Belgique", List.of("Rue de l'Hôtel des Monnaies, 1060 Saint-Gilles"), true));

		assertThat(match.status()).isEqualTo(AddressMatchStatus.RESOLVED);
		assertThat(match.schools()).extracting(SchoolOption::name).containsExactly("Ecole Nouvelle");
		assertThat(match.schools().get(0).street()).isEqualTo("Rue de l'Hôtel des Monnaies 128B");
	}

	@Test
	void googleFailureMakesAddressValidationUnavailableWhileNameSearchStillWorks() {
		var service = service(catalog(NOUVELLE), (regionCode, lines) -> {
			throw new AddressValidationUnavailableException("Google injoignable");
		});

		var match = service.matchAddress("parent",
				new AddressQuery("Belgique", List.of("Rue de l'Hôtel des Monnaies 128B, 1060 Saint-Gilles"), true));

		assertThat(match.status()).isEqualTo(AddressMatchStatus.UNAVAILABLE);
		assertThat(match.schools()).isEmpty();
		assertThat(service.search("parent", "Belgique", "nouvelle", 0, 8).schools())
				.extracting(SchoolOption::name).containsExactly("Ecole Nouvelle");
	}

	@Test
	void addressNormalisedInAnotherCountryThanTheChosenOneYieldsNoSchool() {
		var service = service(catalog(NOUVELLE), googleReturns(new ValidatedAddress("FR",
				"Rue de l'Hôtel des Monnaies, 1060 Saint-Gilles, France", "Rue de l'Hôtel des Monnaies", "1060",
				"Saint-Gilles", false)));

		var match = service.matchAddress("parent",
				new AddressQuery("Belgique", List.of("Rue de l'Hôtel des Monnaies, 1060 Saint-Gilles"), false));

		assertThat(match.status()).isEqualTo(AddressMatchStatus.RESOLVED);
		assertThat(match.address().regionCode()).isEqualTo("FR");
		assertThat(match.schools()).isEmpty();
	}

	@Test
	void addressWithoutPostalCodeOrCityIsIncompleteEvenOnceConfirmed() {
		var service = service(catalog(NOUVELLE), googleReturns(new ValidatedAddress("BE",
				"Rue de l'Hôtel des Monnaies, Belgique", "Rue de l'Hôtel des Monnaies", "", "", true)));

		var match = service.matchAddress("parent",
				new AddressQuery("Belgique", List.of("Rue de l'Hôtel des Monnaies"), true));

		assertThat(match.status()).isEqualTo(AddressMatchStatus.INCOMPLETE);
		assertThat(match.address().formattedAddress()).isEqualTo("Rue de l'Hôtel des Monnaies, Belgique");
		assertThat(match.schools()).isEmpty();
	}

	@Test
	void hamoirAddressPicksTheSchoolOfThatStreetOnlyAndAnUnknownStreetMatchesNone() {
		var saintJoseph = new CatalogSchool(10, "Ecole fondamentale libre Saint-Joseph de Hamoir", "Belgique",
				"Maternelle ordinaire, Primaire ordinaire", "4180", "Raidillon du Thier 2", "Hamoir");
		var communale = new CatalogSchool(11, "Ecole communale fondamentale", "Belgique",
				"Maternelle ordinaire, Primaire ordinaire", "4180", "Rue des Ecoles 9", "Hamoir");
		var catalog = catalog(saintJoseph, communale);

		var onStreet = service(catalog, googleReturns(new ValidatedAddress("BE", "Rue des Écoles 9, 4180 Hamoir, Belgique",
				"Rue des Écoles", "4180", "Hamoir", false)))
				.matchAddress("parent", new AddressQuery("Belgique", List.of("rue des écoles 9 hamoir"), false));
		var elsewhere = service(catalog, googleReturns(new ValidatedAddress("BE", "Rue du Pont 1, 4180 Hamoir, Belgique",
				"Rue du Pont", "4180", "Hamoir", false)))
				.matchAddress("parent", new AddressQuery("Belgique", List.of("rue du pont 1 hamoir"), false));

		assertThat(onStreet.status()).isEqualTo(AddressMatchStatus.RESOLVED);
		assertThat(onStreet.schools()).extracting(SchoolOption::id).containsExactly(11L);
		assertThat(elsewhere.status()).isEqualTo(AddressMatchStatus.RESOLVED);
		assertThat(elsewhere.schools()).isEmpty();
	}

	@Test
	void addressMatchProposesAtMostEightSchools() {
		CatalogSchool[] ten = new CatalogSchool[10];
		for (int i = 0; i < ten.length; i++) {
			ten[i] = new CatalogSchool(i + 1, "Ecole " + i, "Belgique", "Primaire ordinaire", "1060",
					"Rue de l'Hôtel des Monnaies " + (i + 1), "Saint-Gilles");
		}
		var service = service(catalog(ten), googleReturns(new ValidatedAddress("BE",
				"Rue de l'Hôtel des Monnaies, 1060 Saint-Gilles, Belgique", "Rue de l'Hôtel des Monnaies", "1060",
				"Saint-Gilles", false)));

		var match = service.matchAddress("teacher",
				new AddressQuery("Belgique", List.of("Rue de l'Hôtel des Monnaies, 1060"), false));

		assertThat(match.schools()).hasSize(8);
	}

	@Test
	void addressMatchIsRefusedOutsideParentAndTeacherSpaces() {
		var service = service(catalog(NOUVELLE), googleMustNotBeCalled());

		assertThatThrownBy(() -> service.matchAddress("admin", new AddressQuery("Belgique", List.of("x"), false)))
				.isInstanceOfSatisfying(AuthDomainException.class,
						ex -> assertThat(ex.getErrorCode()).isEqualTo(AuthErrorCode.FORBIDDEN));
		assertThat(googleCalls).isEmpty();
	}

	private SchoolCatalogSearchService service(SchoolCatalogPort catalog, AddressValidationPort google) {
		return new SchoolCatalogSearchService(catalog, google);
	}

	private AddressValidationPort googleMustNotBeCalled() {
		return (regionCode, lines) -> {
			googleCalls.add(regionCode);
			throw new AssertionError("Google ne doit pas être appelé");
		};
	}

	private AddressValidationPort googleReturns(ValidatedAddress address) {
		return (regionCode, lines) -> {
			googleCalls.add(regionCode);
			return address;
		};
	}

	private static SchoolCatalogPort catalog(CatalogSchool... schools) {
		return () -> List.of(schools);
	}
}
