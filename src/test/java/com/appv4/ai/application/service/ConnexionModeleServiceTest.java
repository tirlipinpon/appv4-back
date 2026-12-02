package com.appv4.ai.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.appv4.ai.application.BesoinIaException;
import com.appv4.ai.application.CompletionIa;
import com.appv4.ai.application.ConnexionModele;
import com.appv4.ai.application.EssaiConnexion;
import com.appv4.ai.application.MessageIa;
import com.appv4.ai.application.port.out.ConnexionModelePort;
import com.appv4.ai.application.port.out.ConnexionModelePort.Secrete;
import com.appv4.ai.application.port.out.FournisseurIaPort;
import com.appv4.ai.application.port.out.RouteBesoin;
import com.appv4.ai.application.port.out.RouteBesoinPort;
import com.appv4.auth.application.port.out.ActiveRolePort;

class ConnexionModeleServiceTest {

	private static final long ADMIN = 1L;
	private static final long PARENT = 2L;

	private final ActiveRolePort roles = mock(ActiveRolePort.class);
	private static final Instant MAINTENANT = Instant.parse("2026-12-02T09:00:00Z");

	private final MemoryConnexions connexions = new MemoryConnexions();
	private final MemoryRoutes routes = new MemoryRoutes();
	private final StubFournisseur openai = new StubFournisseur("openai");
	private ConnexionModeleService service;

	@BeforeEach
	void adminSeul() {
		when(roles.hasAdminRole(ADMIN)).thenReturn(true);
		when(roles.hasAdminRole(PARENT)).thenReturn(false);
		service = new ConnexionModeleService(
				roles,
				connexions,
				routes,
				List.of(openai),
				Clock.fixed(MAINTENANT, ZoneOffset.UTC));
	}

	@Test
	void creerRelitLeModeleSansLaCle() {
		ConnexionModele creee = service.creer(ADMIN, " openai ", " mini ", " cle-secrete ");

		assertThat(creee.fournisseur()).isEqualTo("openai");
		assertThat(creee.modele()).isEqualTo("mini");
		assertThat(service.lister(ADMIN)).containsExactly(creee);
		assertThat(connexions.cleDe(creee.id())).isEqualTo("cle-secrete");
	}

	@Test
	void unEssaiReussiRenvoieLeTexteDuFournisseur() {
		ConnexionModele creee = service.creer(ADMIN, "openai", "mini", "cle");
		openai.texte = "pong";

		EssaiConnexion essai = service.essayer(ADMIN, creee.id());

		assertThat(essai.succes()).isTrue();
		assertThat(essai.message()).isEqualTo("pong");
		assertThat(openai.modeles).containsExactly("mini");
		assertThat(openai.cles).containsExactly("cle");
	}

	@Test
	void unEssaiRateNeReussitPas() {
		ConnexionModele creee = service.creer(ADMIN, "openai", "mini", "cle");
		openai.echec = new BesoinIaException("panne");

		EssaiConnexion essai = service.essayer(ADMIN, creee.id());

		assertThat(essai.succes()).isFalse();
		assertThat(essai.message()).isEqualTo("panne");
	}

	@Test
	void uneCleVideNEcritRien() {
		assertThatThrownBy(() -> service.creer(ADMIN, "openai", "mini", "  "))
				.isInstanceOf(BesoinIaException.class)
				.hasMessage(ConnexionModeleService.CLE_VIDE);
		assertThat(service.lister(ADMIN)).isEmpty();
	}

	@Test
	void unModeleDejaBrancherEstRefuse() {
		service.creer(ADMIN, "openai", "mini", "cle");

		assertThatThrownBy(() -> service.creer(ADMIN, "deepseek", "mini", "autre"))
				.isInstanceOf(BesoinIaException.class)
				.hasMessage(ConnexionModeleService.MODELE_DEJA);
		assertThat(service.lister(ADMIN)).hasSize(1);
	}

	@Test
	void uneMaisonSansAdresseEstGardeeEtLEssaiEchoue() {
		ConnexionModele creee = service.creer(ADMIN, "qwen", "qwen4", "cle");

		EssaiConnexion essai = service.essayer(ADMIN, creee.id());

		assertThat(essai.succes()).isFalse();
		assertThat(essai.message()).isEqualTo(ConnexionModeleService.SANS_ADAPTATEUR);
		ConnexionModele relue = service.lister(ADMIN).get(0);
		assertThat(relue.essaiReussi()).isFalse();
		assertThat(relue.parDefaut()).isFalse();
	}

	@Test
	void lePremierEssaiReussiPrendLaMarqueEtLeSecondNeLaPrendPas() {
		ConnexionModele mini = service.creer(ADMIN, "openai", "mini", "cle");
		ConnexionModele grand = service.creer(ADMIN, "openai", "grand", "cle");
		openai.texte = "pong";

		service.essayer(ADMIN, mini.id());
		service.essayer(ADMIN, grand.id());

		assertThat(service.lister(ADMIN))
				.filteredOn(ConnexionModele::parDefaut)
				.extracting(ConnexionModele::modele)
				.containsExactly("mini");
	}

	@Test
	void unEssaiRateDuDefautPasseLaMarqueEtDecrocheLeBesoin() {
		ConnexionModele mini = service.creer(ADMIN, "openai", "mini", "cle");
		ConnexionModele grand = service.creer(ADMIN, "openai", "grand", "cle");
		routes.enregistrer(new RouteBesoin("question-draft", "Questions", "openai", "mini", true));
		service.essayer(ADMIN, mini.id());
		service.essayer(ADMIN, grand.id());
		openai.echec = new RuntimeException("plus de crédit");

		EssaiConnexion essai = service.essayer(ADMIN, mini.id());

		assertThat(essai.succes()).isFalse();
		assertThat(essai.message()).isEqualTo("plus de crédit");
		assertThat(service.lister(ADMIN))
				.filteredOn(ConnexionModele::parDefaut)
				.extracting(ConnexionModele::modele)
				.containsExactly("grand");
		RouteBesoin decroche = routes.trouver("question-draft").orElseThrow();
		assertThat(decroche.fournisseur()).isEqualTo("openai");
		assertThat(decroche.modele()).isEqualTo("grand");
		assertThat(decroche.avertissement()).isEqualTo(RepliBesoin.essaiRate("openai", "mini"));

		openai.echec = null;
		service.essayer(ADMIN, mini.id());

		assertThat(routes.trouver("question-draft").orElseThrow().modele()).isEqualTo("grand");
	}

	@Test
	void remplacerLaCleEffaceLEssaiEtDecrocheLeBesoin() {
		ConnexionModele mini = service.creer(ADMIN, "openai", "mini", "cle");
		ConnexionModele grand = service.creer(ADMIN, "openai", "grand", "cle");
		routes.enregistrer(new RouteBesoin("question-draft", "Questions", "openai", "mini", true));
		service.essayer(ADMIN, mini.id());
		service.essayer(ADMIN, grand.id());

		service.remplacerCle(ADMIN, mini.id(), "autre");

		ConnexionModele relue = service.lister(ADMIN).stream()
				.filter(ligne -> ligne.id() == mini.id())
				.findFirst()
				.orElseThrow();
		assertThat(relue.essaiReussi()).isFalse();
		assertThat(connexions.cleDe(mini.id())).isEqualTo("autre");
		RouteBesoin decroche = routes.trouver("question-draft").orElseThrow();
		assertThat(decroche.modele()).isEqualTo("grand");
		assertThat(decroche.avertissement()).isEqualTo(RepliBesoin.cleRemplacee("openai", "mini"));
	}

	@Test
	void supprimerDecrocheLeBesoinVersLeDefautRestant() {
		ConnexionModele mini = service.creer(ADMIN, "openai", "mini", "cle");
		ConnexionModele grand = service.creer(ADMIN, "openai", "grand", "cle");
		routes.enregistrer(new RouteBesoin("question-draft", "Questions", "openai", "grand", true));
		service.essayer(ADMIN, mini.id());
		service.essayer(ADMIN, grand.id());

		service.supprimer(ADMIN, grand.id());

		assertThat(service.lister(ADMIN)).extracting(ConnexionModele::modele).containsExactly("mini");
		RouteBesoin decroche = routes.trouver("question-draft").orElseThrow();
		assertThat(decroche.modele()).isEqualTo("mini");
		assertThat(decroche.avertissement()).isEqualTo(RepliBesoin.supprimee("openai", "grand"));
	}

	@Test
	void unParentEstRefuseEtRienNEstEcrit() {
		assertThatThrownBy(() -> service.creer(PARENT, "openai", "mini", "cle"))
				.isInstanceOf(BesoinIaException.class)
				.hasMessage(ConnexionModeleService.INTERDIT);
		assertThat(connexions.lister()).isEmpty();
	}

	private static final class MemoryConnexions implements ConnexionModelePort {
		private final Map<Long, Ligne> rows = new LinkedHashMap<>();
		private long next = 1L;

		@Override
		public ConnexionModele enregistrer(String fournisseur, String modele, String cle) {
			long id = next++;
			Ligne ligne = new Ligne(id, fournisseur, modele, cle);
			rows.put(id, ligne);
			return ligne.vue();
		}

		@Override
		public List<ConnexionModele> lister() {
			return rows.values().stream().map(Ligne::vue).toList();
		}

		@Override
		public Optional<ConnexionModele> parModele(String modele) {
			return rows.values().stream().filter(ligne -> ligne.modele.equals(modele)).map(Ligne::vue).findFirst();
		}

		@Override
		public Optional<Secrete> trouver(long id) {
			Ligne ligne = rows.get(id);
			return ligne == null ? Optional.empty() : Optional.of(ligne.secrete());
		}

		@Override
		public Optional<Secrete> trouverParCouple(String fournisseur, String modele) {
			Secrete derniere = null;
			for (Ligne ligne : rows.values()) {
				if (ligne.fournisseur.equals(fournisseur) && ligne.modele.equals(modele)) {
					derniere = ligne.secrete();
				}
			}
			return Optional.ofNullable(derniere);
		}

		@Override
		public ConnexionModele remplacerCle(long id, String cle) {
			Ligne ligne = rows.get(id);
			ligne.cle = cle;
			ligne.essaiReussi = false;
			ligne.parDefaut = false;
			ligne.essaiLe = null;
			return ligne.vue();
		}

		@Override
		public void supprimer(long id) {
			rows.remove(id);
		}

		@Override
		public ConnexionModele noterEssai(long id, boolean reussi, Instant quand) {
			Ligne ligne = rows.get(id);
			ligne.essaiReussi = reussi;
			ligne.essaiLe = reussi ? quand : null;
			if (!reussi) {
				ligne.parDefaut = false;
			}
			return ligne.vue();
		}

		@Override
		public void definirDefaut(Long id) {
			for (Ligne ligne : rows.values()) {
				ligne.parDefaut = id != null && ligne.id == id;
			}
		}

		private String cleDe(long id) {
			return rows.get(id).cle;
		}

		private static final class Ligne {
			private final long id;
			private final String fournisseur;
			private final String modele;
			private String cle;
			private boolean essaiReussi;
			private boolean parDefaut;
			private Instant essaiLe;

			private Ligne(long id, String fournisseur, String modele, String cle) {
				this.id = id;
				this.fournisseur = fournisseur;
				this.modele = modele;
				this.cle = cle;
			}

			private ConnexionModele vue() {
				return new ConnexionModele(id, fournisseur, modele, essaiReussi, parDefaut, essaiLe);
			}

			private Secrete secrete() {
				return new Secrete(id, fournisseur, modele, cle, essaiReussi);
			}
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

	private static final class StubFournisseur implements FournisseurIaPort {
		private final String code;
		private final List<String> modeles = new ArrayList<>();
		private final List<String> cles = new ArrayList<>();
		private String texte = "pong";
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
			if (echec != null) {
				throw echec;
			}
			return new CompletionIa(texte, null);
		}
	}
}
