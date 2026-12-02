package com.appv4.ai.infrastructure.adapter.out.persistence;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import com.appv4.ai.application.ConnexionModele;
import com.appv4.ai.application.port.out.ConnexionModelePort;

/**
 * Branchements en base.
 *
 * <p><b>Business :</b> la liste n'emporte pas la clé. L'essai réussi et la marque, si.
 * <p><b>Technique :</b> la clé n'est lue que pour {@link #trouver} et {@link #trouverParCouple}.
 * <p><b>Métier / flow :</b> adaptateur out du branchement.
 */
public class ConnexionModelePersistenceAdapter implements ConnexionModelePort {

	private final BackAiConnectionJpaRepository connexions;

	public ConnexionModelePersistenceAdapter(BackAiConnectionJpaRepository connexions) {
		this.connexions = connexions;
	}

	@Override
	public ConnexionModele enregistrer(String fournisseur, String modele, String cle) {
		return vue(connexions.save(new BackAiConnectionEntity(fournisseur, modele, cle)));
	}

	@Override
	public List<ConnexionModele> lister() {
		return connexions.findAll().stream().map(this::vue).toList();
	}

	@Override
	public Optional<ConnexionModele> parModele(String modele) {
		return connexions.findByModel(modele).map(this::vue);
	}

	@Override
	public Optional<Secrete> trouver(long id) {
		return connexions.findById(id).map(this::secrete);
	}

	@Override
	public Optional<Secrete> trouverParCouple(String fournisseur, String modele) {
		return connexions.findFirstByProviderAndModelOrderByIdDesc(fournisseur, modele).map(this::secrete);
	}

	@Override
	public ConnexionModele remplacerCle(long id, String cle) {
		BackAiConnectionEntity row = connexions.findById(id).orElseThrow();
		row.remplacerCle(cle);
		return vue(connexions.save(row));
	}

	@Override
	public void supprimer(long id) {
		connexions.deleteById(id);
	}

	@Override
	public ConnexionModele noterEssai(long id, boolean reussi, Instant quand) {
		BackAiConnectionEntity row = connexions.findById(id).orElseThrow();
		row.noterEssai(reussi, quand);
		return vue(connexions.save(row));
	}

	@Override
	public void definirDefaut(Long id) {
		for (BackAiConnectionEntity row : connexions.findAll()) {
			if (row.isDefault()) {
				row.marquerDefaut(false);
				connexions.save(row);
			}
		}
		if (id == null) {
			return;
		}
		BackAiConnectionEntity choisi = connexions.findById(id).orElseThrow();
		choisi.marquerDefaut(true);
		connexions.save(choisi);
	}

	private ConnexionModele vue(BackAiConnectionEntity row) {
		return new ConnexionModele(
				row.getId(),
				row.getProvider(),
				row.getModel(),
				row.isTestedOk(),
				row.isDefault(),
				row.getTestedAt());
	}

	private Secrete secrete(BackAiConnectionEntity row) {
		return new Secrete(row.getId(), row.getProvider(), row.getModel(), row.getApiKey(), row.isTestedOk());
	}
}
