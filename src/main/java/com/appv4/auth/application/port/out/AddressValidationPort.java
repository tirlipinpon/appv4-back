package com.appv4.auth.application.port.out;

import java.util.List;

/**
 * Validation d'une adresse postale saisie par un adulte (BACK-96, ADR 0032).
 *
 * <p><b>Business :</b> un parent ou un professeur qui connaît l'adresse de l'école, mais pas son nom
 * exact, la tape une fois. On ne compare pas ce texte brut à l'annuaire : on le fait d'abord
 * normaliser (rue, code postal, commune), puis on cherche les écoles qui y correspondent.
 * <p><b>Technique :</b> une seule opération synchrone. L'adapter Google Address Validation la réalise
 * côté back, avec une clé hors git. Le navigateur n'appelle jamais Google.
 * <p><b>Métier / flow hexa :</b> port <i>out</i> appelé par {@code SchoolCatalogSearchService}
 * uniquement sur la voie « adresse ». La recherche par nom ne passe jamais par ici.
 * Une panne lève {@link AddressValidationUnavailableException} : le service répond « indisponible »,
 * sans inventer d'école.
 */
@FunctionalInterface
public interface AddressValidationPort {

	/**
	 * @param regionCode   code région CLDR attendu (ex. {@code BE}, {@code FR})
	 * @param addressLines lignes telles que l'adulte les a saisies, dans l'ordre d'enveloppe
	 * @return l'adresse normalisée et le besoin de confirmation
	 * @throws AddressValidationUnavailableException clé absente, réseau, quota ou réponse illisible
	 */
	ValidatedAddress validate(String regionCode, List<String> addressLines);

	/**
	 * Adresse après normalisation par le fournisseur.
	 *
	 * @param regionCode        région renvoyée (peut différer de celle demandée)
	 * @param formattedAddress  adresse sur une ligne, à montrer pour confirmation
	 * @param street            nom de la voie, sans numéro (ex. {@code Rue de l'Hôtel des Monnaies})
	 * @param postalCode        code postal, vide si le fournisseur n'en a pas trouvé
	 * @param city              commune, vide si le fournisseur n'en a pas trouvé
	 * @param needsConfirmation le fournisseur a corrigé, deviné ou pas confirmé une partie : l'adulte
	 *                          doit relire l'adresse avant qu'on cherche des écoles
	 */
	record ValidatedAddress(String regionCode, String formattedAddress, String street, String postalCode,
			String city, boolean needsConfirmation) {

		public ValidatedAddress {
			regionCode = regionCode == null ? "" : regionCode;
			formattedAddress = formattedAddress == null ? "" : formattedAddress;
			street = street == null ? "" : street;
			postalCode = postalCode == null ? "" : postalCode;
			city = city == null ? "" : city;
		}
	}

	/** Le fournisseur n'a pas pu répondre. Le message ne contient ni la clé ni l'adresse saisie. */
	class AddressValidationUnavailableException extends RuntimeException {

		private static final long serialVersionUID = 1L;

		public AddressValidationUnavailableException(String message) {
			super(message);
		}

		public AddressValidationUnavailableException(String message, Throwable cause) {
			super(message, cause);
		}
	}
}
