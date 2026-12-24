package com.appv4.ai.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.appv4.ai.application.AppelEnregistre;
import com.appv4.ai.application.BesoinIaException;
import com.appv4.ai.application.CompletionIa;
import com.appv4.ai.application.ExecutionCentre;
import com.appv4.ai.application.LienBesoin;
import com.appv4.ai.application.ModeleCentre;
import com.appv4.ai.application.port.out.ControlCenterPort;
import com.appv4.ai.application.ConnexionModele;
import com.appv4.ai.application.CumulJour;
import com.appv4.ai.application.MessageIa;
import com.appv4.ai.application.ReponseIa;
import com.appv4.ai.application.UsageIa;
import com.appv4.ai.application.port.out.ConnexionModelePort;
import com.appv4.ai.application.port.out.ConnexionModelePort.Secrete;
import com.appv4.ai.application.port.out.FournisseurIaPort;
import com.appv4.ai.application.port.out.RouteBesoin;
import com.appv4.ai.application.port.out.RouteBesoinPort;
import com.appv4.ai.application.port.out.UsageBesoinPort;

class DemanderBesoinServiceTest {

	private final MemoryRoutes routes = new MemoryRoutes();
	private final MemoryConnexions connexions = new MemoryConnexions();
	private final MemoryUsage usage = new MemoryUsage();
	private final StubFournisseur fournisseurA = new StubFournisseur("A");
	private final StubFournisseur fournisseurB = new StubFournisseur("B");
	private final Clock midi = Clock.fixed(Instant.parse("2026-11-24T12:00:00Z"), ZoneOffset.UTC);
	private DemanderBesoinService service;

	@BeforeEach
	void serviceSansDepart() {
		service = service(List.of(), midi);
	}

	@Test
	void unAppelUtiliseLaCleDeLaConnexionDuMemeCouple() {
		ouvrir("question-draft", "A", "M1", true, "cle-connexion");

		service.demander("question-draft", List.of(new MessageIa("user", "bonjour")));

		assertThat(fournisseurA.cles).containsExactly("cle-connexion");
		assertThat(fournisseurA.modeles).containsExactly("M1");
	}

	@Test
	void deuxConnexionsDuMemeCouplePrennentLaPlusRecente() {
		connexions.enregistrer("A", "M1", "ancienne");
		connexions.enregistrer("A", "M1", "recente");
		routes.enregistrer(route("question-draft", "A", "M1", true));

		service.demander("question-draft", List.of());

		assertThat(fournisseurA.cles).containsExactly("recente");
	}

	@Test
	void unEssaiNonReussiNAppellePasEtNEcritPasDUsage() {
		connexions.ratee("A", "M1", "cle");
		routes.enregistrer(route("question-draft", "A", "M1", true));

		assertThatThrownBy(() -> service.demander("question-draft", List.of()))
				.isInstanceOf(BesoinIaException.class)
				.hasMessage(DemanderBesoinService.SANS_CONNEXION);
		assertThat(fournisseurA.modeles).isEmpty();
		assertThat(usage.appels()).isEmpty();
		assertThat(routes.trouver("question-draft")).contains(route("question-draft", "A", "M1", true));
	}

	@Test
	void sansConnexionPourLeCoupleLAppelEstRefuse() {
		routes.enregistrer(route("question-draft", "A", "M1", true));

		assertThatThrownBy(() -> service.demander("question-draft", List.of()))
				.isInstanceOf(BesoinIaException.class)
				.hasMessage(DemanderBesoinService.SANS_CONNEXION);
		assertThat(fournisseurA.modeles).isEmpty();
		assertThat(usage.appels()).isEmpty();
	}

	@Test
	void questionDraftPartSurLeFournisseurEtLeModeleDeSaRoute() {
		ouvrir("question-draft", "A", "M1", true, "cle");

		ReponseIa reponse = service.demander("question-draft", List.of(new MessageIa("user", "bonjour")));

		assertThat(reponse.fournisseur()).isEqualTo("A");
		assertThat(reponse.modele()).isEqualTo("M1");
		assertThat(reponse.texte()).isEqualTo("réponse M1");
		assertThat(fournisseurA.modeles).containsExactly("M1");
		assertThat(fournisseurB.modeles).isEmpty();
	}

	@Test
	void changerLaRouteEnvoieLAppelSuivantSansRejouerLePremier() {
		ouvrir("question-draft", "A", "M1", true, "cle-a");
		service.demander("question-draft", List.of(new MessageIa("user", "un")));
		ouvrir("question-draft", "B", "M2", true, "cle-b");

		ReponseIa suivante = service.demander("question-draft", List.of(new MessageIa("user", "deux")));

		assertThat(suivante.fournisseur()).isEqualTo("B");
		assertThat(suivante.modele()).isEqualTo("M2");
		assertThat(fournisseurA.modeles).containsExactly("M1");
		assertThat(fournisseurB.modeles).containsExactly("M2");
		assertThat(fournisseurA.cles).containsExactly("cle-a");
		assertThat(fournisseurB.cles).containsExactly("cle-b");
	}

	@Test
	void unBesoinAbsentDeLaTableEtDuDepartNAppelleAucunFournisseur() {
		assertThatThrownBy(() -> service.demander("question-draft", List.of()))
				.isInstanceOf(BesoinIaException.class)
				.hasMessage(DemanderBesoinService.ABSENT);
		assertThat(fournisseurA.modeles).isEmpty();
		assertThat(fournisseurB.modeles).isEmpty();
	}

	@Test
	void uneTableVidePrendLesRoutesDeDepart() {
		RouteBesoin depart = new RouteBesoin("question-draft", "Proposer des questions", "A", "M1", true);
		connexions.enregistrer("A", "M1", "cle");
		service = service(List.of(depart), midi);

		ReponseIa reponse = service.demander("question-draft", List.of());

		assertThat(reponse.texte()).isEqualTo("réponse M1");
		assertThat(routes.trouver("question-draft")).contains(depart);
	}

	@Test
	void unBesoinInactifNAppellePasLeFournisseur() {
		ouvrir("question-draft", "A", "M1", false, "cle");

		assertThatThrownBy(() -> service.demander("question-draft", List.of()))
				.isInstanceOf(BesoinIaException.class)
				.hasMessage(DemanderBesoinService.INACTIF);
		assertThat(fournisseurA.modeles).isEmpty();
	}

	@Test
	void unFournisseurSansAdaptateurNInventePasDeReponse() {
		ouvrir("question-draft", "inconnu", "M1", true, "cle");

		assertThatThrownBy(() -> service.demander("question-draft", List.of()))
				.isInstanceOf(BesoinIaException.class)
				.hasMessage(DemanderBesoinService.SANS_ADAPTATEUR);
		assertThat(fournisseurA.modeles).isEmpty();
	}

	@Test
	void answerAnalysisEtLearnerSupportChoisissentLeurPropreFournisseur() {
		ouvrir("answer-analysis", "B", "analyse", true, "cle-b");
		ouvrir("learner-support", "A", "soutien", true, "cle-a");

		assertThat(service.demander("answer-analysis", List.of()).modele()).isEqualTo("analyse");
		assertThat(service.demander("learner-support", List.of()).modele()).isEqualTo("soutien");
		assertThat(fournisseurB.modeles).containsExactly("analyse");
		assertThat(fournisseurA.modeles).containsExactly("soutien");
	}

	@Test
	void unAppelReussiCompteDouzeEtHuitSurLeJourUtc() {
		ouvrir("question-draft", "A", "M1", true, "cle");
		fournisseurA.usage = new UsageIa(12, 8);

		service.demander("question-draft", List.of(new MessageIa("user", "bonjour")));

		AppelEnregistre appel = usage.appels().get(0);
		assertThat(appel.tokensPrompt()).isEqualTo(12);
		assertThat(appel.tokensReponse()).isEqualTo(8);
		assertThat(appel.tokensTotal()).isEqualTo(20);
		assertThat(appel.usageSignale()).isTrue();
		assertThat(appel.statut()).isEqualTo(DemanderBesoinService.STATUT_OK);
		assertThat(appel.jourUtc()).isEqualTo(LocalDate.of(2026, 11, 24));
		assertThat(usage.cumuls()).containsExactly(
				new CumulJour(LocalDate.of(2026, 11, 24), "question-draft", "A", "M1", 1, 20));
	}

	@Test
	void unSecondAppelLeMemeJourAugmenteLaMemeLigne() {
		ouvrir("question-draft", "A", "M1", true, "cle");
		fournisseurA.usage = new UsageIa(12, 8);
		service.demander("question-draft", List.of());
		fournisseurA.usage = new UsageIa(5, 5);
		service.demander("question-draft", List.of());

		assertThat(usage.appels()).hasSize(2);
		assertThat(usage.cumuls()).containsExactly(
				new CumulJour(LocalDate.of(2026, 11, 24), "question-draft", "A", "M1", 2, 30));
	}

	@Test
	void unAutreModeleOuvreUneNouvelleLigneEtLaisseLAncienne() {
		ouvrir("question-draft", "A", "M1", true, "cle-a");
		fournisseurA.usage = new UsageIa(12, 8);
		service.demander("question-draft", List.of());
		fournisseurA.usage = new UsageIa(5, 5);
		service.demander("question-draft", List.of());
		ouvrir("question-draft", "B", "M2", true, "cle-b");
		fournisseurB.usage = new UsageIa(4, 4);
		service.demander("question-draft", List.of());

		assertThat(usage.cumuls()).containsExactly(
				new CumulJour(LocalDate.of(2026, 11, 24), "question-draft", "A", "M1", 2, 30),
				new CumulJour(LocalDate.of(2026, 11, 24), "question-draft", "B", "M2", 1, 8));
	}

	@Test
	void minuitEtDemiAParisEnHiverTombeSurLaVeilleUtc() {
		Clock uneHeureMoinsLeQuart = Clock.fixed(Instant.parse("2026-11-23T23:30:00Z"), ZoneOffset.UTC);
		service = service(List.of(), uneHeureMoinsLeQuart);
		ouvrir("question-draft", "A", "M1", true, "cle");
		fournisseurA.usage = new UsageIa(1, 1);

		service.demander("question-draft", List.of());

		assertThat(usage.cumuls().get(0).jourUtc()).isEqualTo(LocalDate.of(2026, 11, 23));
	}

	@Test
	void sansUsageLeCumulCompteLAppelEtZeroToken() {
		ouvrir("question-draft", "A", "M1", true, "cle");

		service.demander("question-draft", List.of());

		assertThat(usage.appels().get(0).tokensTotal()).isZero();
		assertThat(usage.appels().get(0).usageSignale()).isFalse();
		assertThat(usage.cumuls()).containsExactly(
				new CumulJour(LocalDate.of(2026, 11, 24), "question-draft", "A", "M1", 1, 0));
	}

	@Test
	void unFournisseurEnEchecCompteLAppelSansReponseInventee() {
		ouvrir("question-draft", "A", "M1", true, "cle");
		fournisseurA.echec = new BesoinIaException("panne");

		assertThatThrownBy(() -> service.demander("question-draft", List.of()))
				.isInstanceOf(BesoinIaException.class)
				.hasMessage("panne");
		assertThat(routes.trouver("question-draft")).contains(route("question-draft", "A", "M1", true));
		assertThat(usage.appels().get(0).statut()).isEqualTo(DemanderBesoinService.STATUT_ERREUR);
		assertThat(usage.appels().get(0).tokensTotal()).isZero();
		assertThat(usage.cumuls()).containsExactly(
				new CumulJour(LocalDate.of(2026, 11, 24), "question-draft", "A", "M1", 1, 0));
	}

	@Test
	void uneConsigneVideLaisseLesMessagesTelsQuels() {
		ouvrir("question-draft", "A", "M1", true, "cle");

		service.demander("question-draft", List.of(new MessageIa("user", "bonjour")));

		assertThat(fournisseurA.messages).containsExactly(List.of(new MessageIa("user", "bonjour")));
	}

	@Test
	void unAppelControlCenterGardeLeBesoinEtNoteLeModeleReel() {
		routes.enregistrer(new RouteBesoin("question-draft", "Proposer des questions", "openai", "depart", true, "Aide."));
		CentreMemoire centre = new CentreMemoire();
		service = new DemanderBesoinService(
				routes, connexions, List.of(fournisseurA, fournisseurB), List.of(), usage, midi, centre);

		var reponse = service.demander("question-draft", List.of(new MessageIa("user", "bonjour")));

		assertThat(fournisseurA.modeles).isEmpty();
		assertThat(reponse.modele()).isEqualTo("deepseek-flash");
		assertThat(reponse.texte()).isEqualTo("réponse centre");
		assertThat(routes.trouver("question-draft").orElseThrow().consigne()).isEqualTo("Aide.");
		assertThat(centre.messages.get(0)).containsExactly(
				new MessageIa("system", "Aide."),
				new MessageIa("user", "bonjour"));
		assertThat(usage.appels().get(0).modele()).isEqualTo("deepseek-flash");
	}

	@Test
	void sansModeleControlCenterLAppelNePartPasEtLaConnexionReste() {
		ouvrir("question-draft", "A", "M1", true, "cle-connexion");
		CentreMemoire centre = new CentreMemoire();
		centre.configure = false;
		service = new DemanderBesoinService(
				routes, connexions, List.of(fournisseurA, fournisseurB), List.of(), usage, midi, centre);

		assertThatThrownBy(() -> service.demander("question-draft", List.of()))
				.isInstanceOf(BesoinIaException.class)
				.hasMessage(DemanderBesoinService.SANS_MODELE_CENTRE);
		assertThat(fournisseurA.cles).isEmpty();
		assertThat(connexions.lister()).hasSize(1);
		assertThat(usage.appels()).isEmpty();
	}

	@Test
	void laConsignePartEnPremierEtNEstPasStockeeDansLAppel() {
		routes.enregistrer(new RouteBesoin("question-draft", "question-draft", "A", "M1", true, "Aide l'enfant."));
		connexions.enregistrer("A", "M1", "cle");

		service.demander("question-draft", List.of(new MessageIa("user", "bonjour")));

		assertThat(fournisseurA.messages).containsExactly(List.of(
				new MessageIa("system", "Aide l'enfant."),
				new MessageIa("user", "bonjour")));
		assertThat(usage.appels()).hasSize(1);
	}

	private void ouvrir(String code, String fournisseur, String modele, boolean actif, String cle) {
		routes.enregistrer(route(code, fournisseur, modele, actif));
		connexions.enregistrer(fournisseur, modele, cle);
	}

	private DemanderBesoinService service(List<RouteBesoin> depart, Clock clock) {
		return new DemanderBesoinService(
				routes, connexions, List.of(fournisseurA, fournisseurB), depart, usage, clock);
	}

	private static RouteBesoin route(String code, String fournisseur, String modele, boolean actif) {
		return new RouteBesoin(code, code, fournisseur, modele, actif);
	}

	private static final class CentreMemoire implements ControlCenterPort {
		private boolean configure = true;
		private final List<List<MessageIa>> messages = new ArrayList<>();

		@Override
		public boolean actif() {
			return true;
		}

		@Override
		public void assurerApplication() {
		}

		@Override
		public void declarer(String code, String label) {
		}

		@Override
		public List<ModeleCentre> modeles() {
			return List.of(new ModeleCentre("m1", "deepseek", "deepseek-flash", "DeepSeek Flash"));
		}

		@Override
		public Optional<LienBesoin> lien(String code) {
			return Optional.of(new LienBesoin(code, "m1", "deepseek", "deepseek-flash", configure));
		}

		@Override
		public void choisir(String code, String modelId) {
		}

		@Override
		public ExecutionCentre executer(String code, String requestId, List<MessageIa> envoi) {
			messages.add(List.copyOf(envoi));
			return new ExecutionCentre("deepseek", "deepseek-flash", "réponse centre", 3, 2);
		}
	}

	private static final class MemoryRoutes implements RouteBesoinPort {
		private final Map<String, RouteBesoin> rows = new LinkedHashMap<>();

		@Override
		public Optional<RouteBesoin> trouver(String code) {
			return Optional.ofNullable(rows.get(code));
		}

		@Override
		public List<RouteBesoin> toutes() {
			return List.copyOf(rows.values());
		}

		@Override
		public void enregistrer(RouteBesoin route) {
			rows.put(route.code(), route);
		}
	}

	private static final class MemoryConnexions implements ConnexionModelePort {
		private final Map<Long, Secrete> rows = new LinkedHashMap<>();
		private long next = 1L;

		@Override
		public ConnexionModele enregistrer(String fournisseur, String modele, String cle) {
			return poser(fournisseur, modele, cle, true);
		}

		private void ratee(String fournisseur, String modele, String cle) {
			poser(fournisseur, modele, cle, false);
		}

		private ConnexionModele poser(String fournisseur, String modele, String cle, boolean essaiReussi) {
			long id = next++;
			rows.put(id, new Secrete(id, fournisseur, modele, cle, essaiReussi));
			return new ConnexionModele(id, fournisseur, modele, essaiReussi, false, null);
		}

		@Override
		public List<ConnexionModele> lister() {
			return rows.values().stream()
					.map(row -> new ConnexionModele(
							row.id(), row.fournisseur(), row.modele(), row.essaiReussi(), false, null))
					.toList();
		}

		@Override
		public Optional<ConnexionModele> parModele(String modele) {
			return Optional.empty();
		}

		@Override
		public ConnexionModele remplacerCle(long id, String cle) {
			throw new UnsupportedOperationException();
		}

		@Override
		public void supprimer(long id) {
			rows.remove(id);
		}

		@Override
		public ConnexionModele noterEssai(long id, boolean reussi, Instant quand) {
			throw new UnsupportedOperationException();
		}

		@Override
		public void definirDefaut(Long id) {
		}

		@Override
		public Optional<Secrete> trouver(long id) {
			return Optional.ofNullable(rows.get(id));
		}

		@Override
		public Optional<Secrete> trouverParCouple(String fournisseur, String modele) {
			Secrete derniere = null;
			for (Secrete row : rows.values()) {
				if (row.fournisseur().equals(fournisseur) && row.modele().equals(modele)) {
					derniere = row;
				}
			}
			return Optional.ofNullable(derniere);
		}
	}

	private static final class StubFournisseur implements FournisseurIaPort {
		private final String code;
		private final List<String> modeles = new ArrayList<>();
		private final List<String> cles = new ArrayList<>();
		private final List<List<MessageIa>> messages = new ArrayList<>();
		private UsageIa usage;
		private RuntimeException echec;

		private StubFournisseur(String code) {
			this.code = code;
		}

		@Override
		public String code() {
			return code;
		}

		@Override
		public CompletionIa completer(String modele, List<MessageIa> messages) {
			return completer(modele, messages, "");
		}

		@Override
		public CompletionIa completer(String modele, List<MessageIa> messages, String cle) {
			modeles.add(modele);
			cles.add(cle);
			this.messages.add(List.copyOf(messages));
			if (echec != null) {
				throw echec;
			}
			return new CompletionIa("réponse " + modele, usage);
		}
	}

	private static final class MemoryUsage implements UsageBesoinPort {
		private final List<AppelEnregistre> appels = new ArrayList<>();
		private final List<CumulJour> cumuls = new ArrayList<>();

		@Override
		public void noter(AppelEnregistre appel) {
			appels.add(appel);
			for (int i = 0; i < cumuls.size(); i++) {
				CumulJour row = cumuls.get(i);
				if (row.jourUtc().equals(appel.jourUtc())
						&& row.codeBesoin().equals(appel.codeBesoin())
						&& row.fournisseur().equals(appel.fournisseur())
						&& row.modele().equals(appel.modele())) {
					cumuls.set(i, new CumulJour(
							row.jourUtc(),
							row.codeBesoin(),
							row.fournisseur(),
							row.modele(),
							row.appels() + 1,
							row.tokens() + appel.tokensTotal()));
					return;
				}
			}
			cumuls.add(new CumulJour(
					appel.jourUtc(), appel.codeBesoin(), appel.fournisseur(), appel.modele(), 1, appel.tokensTotal()));
		}

		@Override
		public List<AppelEnregistre> appels() {
			return List.copyOf(appels);
		}

		@Override
		public List<CumulJour> cumuls() {
			return List.copyOf(cumuls);
		}
	}
}
