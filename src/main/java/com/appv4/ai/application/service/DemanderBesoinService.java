package com.appv4.ai.application.service;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.appv4.ai.application.AppelEnregistre;
import com.appv4.ai.application.BesoinIaException;
import com.appv4.ai.application.CompletionIa;
import com.appv4.ai.application.MessageIa;
import com.appv4.ai.application.ReponseIa;
import com.appv4.ai.application.UsageIa;
import com.appv4.ai.application.port.in.DemanderBesoinUseCase;
import com.appv4.ai.application.ExecutionCentre;
import com.appv4.ai.application.LienBesoin;
import com.appv4.ai.application.port.out.ConnexionModelePort;
import com.appv4.ai.application.port.out.ControlCenterPort;
import com.appv4.ai.application.port.out.FournisseurIaPort;
import com.appv4.ai.application.port.out.RouteBesoin;
import com.appv4.ai.application.port.out.RouteBesoinPort;
import com.appv4.ai.application.port.out.UsageBesoinPort;

/**
 * Route un besoin vers le modèle configuré (BACK-30, BACK-90).
 *
 * <p><b>Business :</b> l'appel part avec la clé de la connexion du même fournisseur et modèle.
 * Changer le modèle ne rejoue pas l'appel précédent. Un besoin inactif ne part pas.
 * <p><b>Technique :</b> si aucune route n'est encore là, les routes de départ sont posées une fois.
 * <p><b>Métier / flow :</b> port in → route → connexion → adaptateur → cumul du jour UTC.
 */
public class DemanderBesoinService implements DemanderBesoinUseCase {

	static final String ABSENT = "Ce besoin n'a pas de modèle.";
	static final String INACTIF = "Ce besoin est inactif.";
	static final String SANS_ADAPTATEUR = "Ce fournisseur n'a pas d'adaptateur.";
	static final String SANS_CONNEXION = "Aucune connexion pour ce fournisseur et ce modèle.";
	static final String SANS_MODELE_CENTRE = "Ce besoin n'a pas de modèle dans Control Center.";
	static final String STATUT_OK = "ok";
	static final String STATUT_ERREUR = "erreur";

	private final RouteBesoinPort routes;
	private final ConnexionModelePort connexions;
	private final Map<String, FournisseurIaPort> fournisseurs;
	private final List<RouteBesoin> depart;
	private final UsageBesoinPort usage;
	private final Clock clock;
	private final ControlCenterPort centre;

	public DemanderBesoinService(
			RouteBesoinPort routes,
			ConnexionModelePort connexions,
			List<FournisseurIaPort> fournisseurs,
			List<RouteBesoin> depart,
			UsageBesoinPort usage,
			Clock clock) {
		this(routes, connexions, fournisseurs, depart, usage, clock, null);
	}

	public DemanderBesoinService(
			RouteBesoinPort routes,
			ConnexionModelePort connexions,
			List<FournisseurIaPort> fournisseurs,
			List<RouteBesoin> depart,
			UsageBesoinPort usage,
			Clock clock,
			ControlCenterPort centre) {
		this.routes = routes;
		this.connexions = connexions;
		this.fournisseurs = fournisseurs.stream()
				.collect(Collectors.toMap(FournisseurIaPort::code, Function.identity()));
		this.depart = List.copyOf(depart);
		this.usage = usage;
		this.clock = clock;
		this.centre = centre;
	}

	@Override
	public ReponseIa demander(String codeBesoin, List<MessageIa> messages) {
		poserLeDepartSiVide();
		BesoinsProjet.assurer(routes, depart);
		RouteBesoin route = routes.trouver(codeBesoin).orElseThrow(() -> new BesoinIaException(ABSENT));
		if (!route.actif()) {
			throw new BesoinIaException(INACTIF);
		}
		if (centre != null && centre.actif()) {
			return demanderParCentre(route, messages);
		}
		FournisseurIaPort fournisseur = fournisseurs.get(route.fournisseur());
		if (fournisseur == null) {
			throw new BesoinIaException(SANS_ADAPTATEUR);
		}
		String cle = connexions.trouverParCouple(route.fournisseur(), route.modele())
				.filter(ConnexionModelePort.Secrete::essaiReussi)
				.map(ConnexionModelePort.Secrete::cle)
				.filter(text -> text != null && !text.isBlank())
				.orElseThrow(() -> new BesoinIaException(SANS_CONNEXION));
		long debut = clock.millis();
		try {
			CompletionIa completion = fournisseur.completer(route.modele(), avecConsigne(route, messages), cle);
			noter(route, completion.usage(), true, STATUT_OK, debut);
			return new ReponseIa(route.fournisseur(), route.modele(), completion.texte(), completion.usage());
		} catch (RuntimeException ex) {
			noter(route, null, false, STATUT_ERREUR, debut);
			throw ex;
		}
	}

	private ReponseIa demanderParCentre(RouteBesoin route, List<MessageIa> messages) {
		centre.assurerApplication();
		centre.declarer(route.code(), route.nom());
		LienBesoin lien = centre.lien(route.code()).filter(LienBesoin::configured).orElse(null);
		if (lien == null) {
			throw new BesoinIaException(SANS_MODELE_CENTRE);
		}
		long debut = clock.millis();
		try {
			ExecutionCentre execution = centre.executer(
					route.code(),
					route.code() + "-" + clock.millis() + "-" + java.util.UUID.randomUUID(),
					avecConsigne(route, messages));
			String fournisseur = lien.provider().isBlank() ? route.fournisseur() : lien.provider();
			String modele = execution.modelActual() == null || execution.modelActual().isBlank()
					? lien.model()
					: execution.modelActual();
			UsageIa usageIa = execution.tokensInput() == null && execution.tokensOutput() == null
					? null
					: new UsageIa(execution.tokensInput(), execution.tokensOutput());
			noter(route, fournisseur, modele, usageIa, true, STATUT_OK, debut);
			return new ReponseIa(fournisseur, modele, execution.texte(), usageIa);
		} catch (RuntimeException ex) {
			noter(route, lien.provider(), lien.model(), null, false, STATUT_ERREUR, debut);
			throw ex;
		}
	}

	private static List<MessageIa> avecConsigne(RouteBesoin route, List<MessageIa> messages) {
		String consigne = route.consigne() == null ? "" : route.consigne().trim();
		if (consigne.isEmpty()) {
			return messages;
		}
		List<MessageIa> envoi = new ArrayList<>();
		envoi.add(new MessageIa("system", consigne));
		envoi.addAll(messages);
		return envoi;
	}

	private void noter(RouteBesoin route, UsageIa usageIa, boolean signale, String statut, long debut) {
		noter(route, route.fournisseur(), route.modele(), usageIa, signale, statut, debut);
	}

	private void noter(
			RouteBesoin route,
			String fournisseur,
			String modele,
			UsageIa usageIa,
			boolean signale,
			String statut,
			long debut) {
		int prompt = usageIa == null || usageIa.tokensPrompt() == null ? 0 : usageIa.tokensPrompt();
		int reponse = usageIa == null || usageIa.tokensReponse() == null ? 0 : usageIa.tokensReponse();
		Instant instant = clock.instant();
		usage.noter(new AppelEnregistre(
				route.code(),
				fournisseur,
				modele,
				LocalDate.ofInstant(instant, ZoneOffset.UTC),
				prompt,
				reponse,
				prompt + reponse,
				signale && usageIa != null,
				statut,
				clock.millis() - debut,
				instant));
	}

	private void poserLeDepartSiVide() {
		if (!routes.toutes().isEmpty() || depart.isEmpty()) {
			return;
		}
		for (RouteBesoin route : depart) {
			routes.enregistrer(route);
		}
	}
}
