package com.appv4.auth.application.service;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.appv4.auth.application.exception.AuthDomainException;
import com.appv4.auth.application.exception.AuthErrorCode;
import com.appv4.auth.application.port.out.AddressValidationPort;
import com.appv4.auth.application.port.out.AddressValidationPort.AddressValidationUnavailableException;
import com.appv4.auth.application.port.out.AddressValidationPort.ValidatedAddress;
import com.appv4.auth.application.port.out.SchoolCatalogPort;
import com.appv4.auth.application.port.out.SchoolCatalogPort.CatalogSchool;

/**
 * Catalogue École pour les sélecteurs parent et professeur (SCRUM-163, BACK-96).
 *
 * <p><b>Business :</b> l'adulte choisit une École de l'annuaire, jamais un nom libre. Il la trouve
 * par son nom, ou par son adresse quand il ne connaît pas le nom exact.
 * <p><b>Technique :</b> la recherche par nom lit seulement {@link SchoolCatalogPort}. La voie adresse
 * passe d'abord par {@link AddressValidationPort}, puis filtre l'annuaire par pays, code postal,
 * commune et rue. Aucune des deux ne renvoie tout l'annuaire.
 * <p><b>Métier / flow hexa :</b> service applicatif appelé par le controller {@code /api/int/schools}.
 * Port out annuaire (Postgres) + port out validation d'adresse (Google). Panne Google : statut
 * {@link AddressMatchStatus#UNAVAILABLE}, la recherche par nom reste intacte.
 */
public class SchoolCatalogSearchService {

	private static final Map<String, String> REGION_CODES = Map.of("belgique", "BE", "france", "FR");
	private static final int ADDRESS_MATCH_LIMIT = 8;
	private static final java.util.Set<String> STREET_COMPLEMENTS = java.util.Set.of("bte", "boite", "bus", "bis",
			"ter");

	private final SchoolCatalogPort catalog;
	private final AddressValidationPort addressValidation;

	public SchoolCatalogSearchService(SchoolCatalogPort catalog, AddressValidationPort addressValidation) {
		this.catalog = catalog;
		this.addressValidation = addressValidation;
	}

	public SchoolCountries countries(String role) {
		requireParentOrTeacher(role);
		return new SchoolCountries(catalog.countries());
	}

	public SchoolPage search(String role, String country, String query, long afterId, int limit) {
		requireParentOrTeacher(role);
		String countryKey = country == null ? "" : country.trim().toLowerCase(Locale.ROOT);
		String text = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
		if (text.length() > 100 || countryKey.length() > 80) {
			throw new AuthDomainException(AuthErrorCode.BAD_REQUEST, "Recherche trop longue.");
		}
		text = fold(text);
		int size = Math.max(1, Math.min(limit, 40));
		List<CatalogSchool> rows = catalog.search(countryKey, text, Math.max(0, afterId), size + 1);
		boolean more = rows.size() > size;
		List<CatalogSchool> page = more ? rows.subList(0, size) : rows;
		Long next = more ? page.get(page.size() - 1).id() : null;
		return new SchoolPage(page.stream().map(SchoolCatalogSearchService::option).toList(), next);
	}

	public AddressMatch matchAddress(String role, AddressQuery query) {
		requireParentOrTeacher(role);
		String regionCode = REGION_CODES.get(fold(query.country().trim().toLowerCase(Locale.ROOT)));
		if (regionCode == null) {
			return AddressMatch.unavailable();
		}
		ValidatedAddress validated;
		try {
			validated = addressValidation.validate(regionCode, query.addressLines());
		} catch (AddressValidationUnavailableException ex) {
			return AddressMatch.unavailable();
		}
		NormalizedAddress address = new NormalizedAddress(validated.formattedAddress(), validated.street(),
				validated.postalCode(), validated.city(), validated.regionCode());
		if (validated.needsConfirmation() && !query.confirmed()) {
			return new AddressMatch(AddressMatchStatus.NEEDS_CONFIRMATION, address, List.of());
		}
		if (validated.postalCode().isBlank() || validated.city().isBlank()) {
			return new AddressMatch(AddressMatchStatus.INCOMPLETE, address, List.of());
		}
		if (!regionCode.equalsIgnoreCase(validated.regionCode())) {
			return new AddressMatch(AddressMatchStatus.RESOLVED, address, List.of());
		}
		String city = fold(validated.city().trim().toLowerCase(Locale.ROOT));
		String street = streetKey(validated.street());
		List<SchoolOption> schools = catalog.findByPostalCode(query.country().trim(), validated.postalCode().trim())
				.stream()
				.filter(school -> fold(school.city().trim().toLowerCase(Locale.ROOT)).equals(city))
				.filter(school -> streetKey(school.street()).equals(street))
				.limit(ADDRESS_MATCH_LIMIT)
				.map(SchoolCatalogSearchService::option)
				.toList();
		return new AddressMatch(AddressMatchStatus.RESOLVED, address, schools);
	}

	/**
	 * Street name without house number or box: {@code Rue de l'Hôtel des Monnaies 128B} and
	 * {@code rue de l hotel des monnaies} give the same key.
	 */
	private static String streetKey(String street) {
		String words = fold(street.toLowerCase(Locale.ROOT)).replaceAll("[^\\p{L}\\p{N}]+", " ").trim();
		return java.util.Arrays.stream(words.split(" "))
				.filter(word -> !word.isEmpty() && !word.matches(".*\\d.*") && !STREET_COMPLEMENTS.contains(word))
				.collect(java.util.stream.Collectors.joining(" "));
	}

	private static void requireParentOrTeacher(String role) {
		if (!ActiveRoles.PARENT.equals(role) && !ActiveRoles.TEACHER.equals(role)) {
			throw new AuthDomainException(AuthErrorCode.FORBIDDEN, SpaceAccess.DENIED);
		}
	}

	private static String fold(String text) {
		return Normalizer.normalize(text, Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
	}

	private static SchoolOption option(CatalogSchool school) {
		return new SchoolOption(school.id(), school.name(), school.country(), school.street(), school.postalCode(),
				school.city(), SchoolCurricula.offeredBy(school.country(), school.teachingTypes()));
	}

	public record SchoolPage(List<SchoolOption> schools, Long nextCursor) {
	}

	/** Countries present in the directory, in the order the picker lists them. */
	public record SchoolCountries(List<String> countries) {
	}

	/** One directory row as the picker shows it; address fields are empty when the directory has none. */
	public record SchoolOption(long id, String name, String country, String street, String postalCode, String city,
			List<String> grades) {
	}

	/**
	 * @param country      pays choisi dans le sélecteur (une valeur de {@link #countries})
	 * @param addressLines adresse saisie, dans l'ordre d'enveloppe
	 * @param confirmed    l'adulte a relu et accepté l'adresse normalisée renvoyée au tour précédent
	 */
	public record AddressQuery(String country, List<String> addressLines, boolean confirmed) {

		public AddressQuery {
			country = country == null ? "" : country;
			addressLines = addressLines == null ? List.of() : List.copyOf(addressLines);
		}
	}

	/** Outcome of the address path, read by the picker to choose what to show. */
	public enum AddressMatchStatus {
		/** The provider corrected or guessed part of the address: show it and ask to confirm. */
		NEEDS_CONFIRMATION,
		/** Address accepted: {@code schools} lists the matching directory rows (possibly none). */
		RESOLVED,
		/** The normalised address has no postal code or city: nothing to match against. */
		INCOMPLETE,
		/** Address validation cannot be used (provider down, no key, country not mapped). */
		UNAVAILABLE
	}

	/** Normalised address, as returned by the provider. */
	public record NormalizedAddress(String formattedAddress, String street, String postalCode, String city,
			String regionCode) {
	}

	public record AddressMatch(AddressMatchStatus status, NormalizedAddress address, List<SchoolOption> schools) {

		static AddressMatch unavailable() {
			return new AddressMatch(AddressMatchStatus.UNAVAILABLE, null, List.of());
		}
	}
}
