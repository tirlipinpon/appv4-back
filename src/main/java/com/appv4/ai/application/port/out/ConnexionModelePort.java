package com.appv4.ai.application.port.out;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import com.appv4.ai.application.ConnexionModele;

/**
 * Branchements enregistrés.
 *
 * <p><b>Business :</b> la clé sert à l'essai et à l'appel. Elle ne sort pas dans la liste.
 * <p><b>Technique :</b> {@link Secrete} reste dans le module. L'API ne la reprend pas.
 * <p><b>Métier / flow :</b> port out du branchement, avant l'adaptateur et avant le repli.
 */
public interface ConnexionModelePort {

	ConnexionModele enregistrer(String fournisseur, String modele, String cle);

	List<ConnexionModele> lister();

	Optional<ConnexionModele> parModele(String modele);

	Optional<Secrete> trouver(long id);

	/**
	 * Clé du branchement pour ce couple, s'il existe.
	 * L'appel ne part que lorsque {@link Secrete#essaiReussi()} est vrai.
	 */
	Optional<Secrete> trouverParCouple(String fournisseur, String modele);

	ConnexionModele remplacerCle(long id, String cle);

	void supprimer(long id);

	ConnexionModele noterEssai(long id, boolean reussi, Instant quand);

	void definirDefaut(Long id);

	/**
	 * @param essaiReussi faux pour un branchement neuf. Les tests d'appel qui passent
	 *     le constructeur à quatre arguments décrivent une ligne déjà utilisable.
	 */
	record Secrete(long id, String fournisseur, String modele, String cle, boolean essaiReussi) {

		public Secrete(long id, String fournisseur, String modele, String cle) {
			this(id, fournisseur, modele, cle, true);
		}
	}
}
