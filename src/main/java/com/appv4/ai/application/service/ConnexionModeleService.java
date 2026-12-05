package com.appv4.ai.application.service;

import java.time.Clock;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.appv4.ai.application.BesoinIaException;
import com.appv4.ai.application.ConnexionModele;
import com.appv4.ai.application.EssaiConnexion;
import com.appv4.ai.application.MessageIa;
import com.appv4.ai.application.port.in.ConnexionModeleUseCase;
import com.appv4.ai.application.port.out.ConnexionModelePort;
import com.appv4.ai.application.port.out.ConnexionModelePort.Secrete;
import com.appv4.ai.application.port.out.FournisseurIaPort;
import com.appv4.ai.application.port.out.RouteBesoinPort;
import com.appv4.auth.application.port.out.ActiveRolePort;

/**
 * Garde un branchement et dit si l'essai a répondu.
 *
 * <p><b>Business :</b> l'essai ne compte pas comme un appel de besoin. Une maison sans adresse
 * reste une ligne, et l'essai échoue.
 * <p><b>Technique :</b> la clé n'est pas dans {@link ConnexionModele}. Le nom du modèle est unique.
 * <p><b>Métier / flow :</b> port in admin → branchement → adaptateur, puis repli des besoins.
 */
public class ConnexionModeleService implements ConnexionModeleUseCase {

	static final String INTERDIT = "Réservé à l'admin.";
	static final String CLE_VIDE = "La clé du fournisseur est absente.";
	static final String SANS_ADAPTATEUR = "Ce fournisseur n'a pas d'adaptateur.";
	static final String MODELE_VIDE = "Le modèle est vide.";
	static final String FOURNISSEUR_VIDE = "Le fournisseur est vide.";
	static final String MODELE_DEJA = "Ce modèle est déjà connecté.";
	static final String INCONNUE = "Cette connexion est introuvable.";
	static final String ESSAI_ABSENT = "Cet essai n'a pas répondu.";

	private final ActiveRolePort roles;
	private final ConnexionModelePort connexions;
	private final RouteBesoinPort routes;
	private final Map<String, FournisseurIaPort> fournisseurs;
	private final Clock clock;

	public ConnexionModeleService(
			ActiveRolePort roles,
			ConnexionModelePort connexions,
			RouteBesoinPort routes,
			List<FournisseurIaPort> fournisseurs,
			Clock clock) {
		this.roles = roles;
		this.connexions = connexions;
		this.routes = routes;
		this.fournisseurs = fournisseurs.stream()
				.collect(Collectors.toMap(FournisseurIaPort::code, Function.identity()));
		this.clock = clock;
	}

	@Override
	public List<ConnexionModele> lister(long callerId) {
		exigerAdmin(callerId);
		return connexions.lister();
	}

	@Override
	public ConnexionModele creer(long callerId, String fournisseur, String modele, String cle) {
		exigerAdmin(callerId);
		String maison = fournisseur == null ? "" : fournisseur.trim();
		String nom = modele == null ? "" : modele.trim();
		String secret = cle == null ? "" : cle.trim();
		if (maison.isEmpty()) {
			throw new BesoinIaException(FOURNISSEUR_VIDE);
		}
		if (nom.isEmpty()) {
			throw new BesoinIaException(MODELE_VIDE);
		}
		if (secret.isEmpty()) {
			throw new BesoinIaException(CLE_VIDE);
		}
		if (connexions.parModele(nom).isPresent()) {
			throw new BesoinIaException(MODELE_DEJA);
		}
		return connexions.enregistrer(maison, nom, secret);
	}

	@Override
	public ConnexionModele remplacerCle(long callerId, long connexionId, String cle) {
		exigerAdmin(callerId);
		String secret = cle == null ? "" : cle.trim();
		if (secret.isEmpty()) {
			throw new BesoinIaException(CLE_VIDE);
		}
		ConnexionModele ligne = exiger(connexionId);
		ConnexionModele suivie = connexions.remplacerCle(connexionId, secret);
		assurerDefaut();
		RepliBesoin.detacher(
				routes,
				connexions.lister(),
				ligne.fournisseur(),
				ligne.modele(),
				RepliBesoin.cleRemplacee(ligne.fournisseur(), ligne.modele()));
		return suivie;
	}

	@Override
	public void supprimer(long callerId, long connexionId) {
		exigerAdmin(callerId);
		ConnexionModele ligne = exiger(connexionId);
		connexions.supprimer(connexionId);
		assurerDefaut();
		RepliBesoin.detacher(
				routes,
				connexions.lister(),
				ligne.fournisseur(),
				ligne.modele(),
				RepliBesoin.supprimee(ligne.fournisseur(), ligne.modele()));
	}

	@Override
	public ConnexionModele choisirDefaut(long callerId, long connexionId) {
		exigerAdmin(callerId);
		ConnexionModele ligne = exiger(connexionId);
		if (!ligne.essaiReussi()) {
			throw new BesoinIaException(ESSAI_ABSENT);
		}
		connexions.definirDefaut(connexionId);
		return exiger(connexionId);
	}

	@Override
	public EssaiConnexion essayer(long callerId, long connexionId) {
		exigerAdmin(callerId);
		Secrete secrete = connexions.trouver(connexionId)
				.orElseThrow(() -> new BesoinIaException(INCONNUE, BesoinIaException.Code.NOT_FOUND));
		FournisseurIaPort fournisseur = fournisseurs.get(secrete.fournisseur());
		if (fournisseur == null) {
			invalider(secrete);
			return new EssaiConnexion(false, SANS_ADAPTATEUR);
		}
		try {
			String texte = fournisseur
					.completer(secrete.modele(), List.of(new MessageIa("user", "ping")), secrete.cle())
					.texte();
			connexions.noterEssai(connexionId, true, clock.instant());
			assurerDefaut();
			return new EssaiConnexion(true, texte);
		} catch (RuntimeException ex) {
			invalider(secrete);
			return new EssaiConnexion(false, ex.getMessage());
		}
	}

	private void invalider(Secrete secrete) {
		connexions.noterEssai(secrete.id(), false, null);
		assurerDefaut();
		RepliBesoin.detacher(
				routes,
				connexions.lister(),
				secrete.fournisseur(),
				secrete.modele(),
				RepliBesoin.essaiRate(secrete.fournisseur(), secrete.modele()));
	}

	private void assurerDefaut() {
		List<ConnexionModele> lignes = connexions.lister();
		boolean deja = lignes.stream().anyMatch(ligne -> ligne.parDefaut() && ligne.essaiReussi());
		if (deja) {
			return;
		}
		lignes.stream()
				.filter(ConnexionModele::essaiReussi)
				.max(Comparator.comparing(ConnexionModele::essaiLe, Comparator.nullsFirst(Comparator.naturalOrder())))
				.ifPresentOrElse(ligne -> connexions.definirDefaut(ligne.id()), () -> connexions.definirDefaut(null));
	}

	private ConnexionModele exiger(long connexionId) {
		return connexions.lister().stream()
				.filter(ligne -> ligne.id() == connexionId)
				.findFirst()
				.orElseThrow(() -> new BesoinIaException(INCONNUE, BesoinIaException.Code.NOT_FOUND));
	}

	private void exigerAdmin(long callerId) {
		if (!roles.hasAdminRole(callerId)) {
			throw new BesoinIaException(INTERDIT, BesoinIaException.Code.FORBIDDEN);
		}
	}
}
