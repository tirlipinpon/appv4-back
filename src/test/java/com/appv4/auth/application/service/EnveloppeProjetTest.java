package com.appv4.auth.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class EnveloppeProjetTest {

	@Test
	void litUneQuestionSansPrefixeTexteQuandMarqueEtAttenduSontLa() {
		var lu = EnveloppeProjet.lire("""
				Tu veux toujours créer un drone. Est-ce que tu pourrais me dire quelle taille aura ton drone ?

				ATTENDU: choix
				CHOIX: petit | moyen | grand
				MARQUE: avancee
				""");

		assertThat(lu).isPresent();
		assertThat(lu.get().texte()).contains("quelle taille aura ton drone");
		assertThat(lu.get().attendu()).isEqualTo("choix");
		assertThat(lu.get().choix()).containsExactly("petit", "moyen", "grand");
		assertThat(lu.get().marque()).isEqualTo("avancee");
	}

	@Test
	void gardeLePrefixeTexteQuandIlEstPresent() {
		var lu = EnveloppeProjet.lire("""
				TEXTE: Où volera ton drone ?
				ATTENDU: libre
				MARQUE: avancee
				""");

		assertThat(lu).isPresent();
		assertThat(lu.get().texte()).isEqualTo("Où volera ton drone ?");
		assertThat(lu.get().attendu()).isEqualTo("libre");
	}

	@Test
	void recupereUneProseDeReformulationSansLabels() {
		var lu = EnveloppeProjet.recupererProse(
				"reformulation",
				"Tu veux créer un drone qui est facile à faire.");

		assertThat(lu).isPresent();
		assertThat(lu.get().texte()).isEqualTo("Tu veux créer un drone qui est facile à faire.");
		assertThat(lu.get().marque()).isEqualTo("avancee");
	}

	@Test
	void recupereUneProseDePrecisionCommeQuestionLibre() {
		var lu = EnveloppeProjet.recupererProse(
				"precision",
				"Super ! Que veux-tu faire avec ton drone ?");

		assertThat(lu).isPresent();
		assertThat(lu.get().attendu()).isEqualTo("libre");
		assertThat(lu.get().marque()).isEqualTo("avancee");
	}

	@Test
	void detacheUnChoixColleDansLaQuestionPourDesBoutons() {
		var lu = EnveloppeProjet.recupererProse(
				"precision",
				"Tu veux un petit potager pour quelques légumes. Est-ce que tu veux planter des légumes "
						+ "spécifiques, ou est-ce que tu veux choisir parmi plusieurs ? "
						+ "Choisis : CHOIX: spécifiques | plusieurs.");

		assertThat(lu).isPresent();
		assertThat(lu.get().attendu()).isEqualTo("choix");
		assertThat(lu.get().choix()).containsExactly("spécifiques", "plusieurs");
		assertThat(lu.get().autre()).isTrue();
		assertThat(lu.get().texte()).doesNotContain("CHOIX:");
		assertThat(lu.get().texte()).contains("petit potager");
	}

	@Test
	void litUnChoixInlineMemeAvecMarque() {
		var lu = EnveloppeProjet.lire("""
				TEXTE: Tu veux des fleurs ou des légumes ? Choisis : CHOIX: fleurs | légumes
				MARQUE: avancee
				""");

		assertThat(lu).isPresent();
		assertThat(lu.get().attendu()).isEqualTo("choix");
		assertThat(lu.get().choix()).containsExactly("fleurs", "légumes");
		assertThat(lu.get().texte()).isEqualTo("Tu veux des fleurs ou des légumes ?");
		assertThat(lu.get().autre()).isTrue();
	}

	@Test
	void extraitUneListeOuCommeBoutons() {
		var lu = EnveloppeProjet.recupererProse(
				"precision",
				"Tu peux mettre des poivrons, des radis ou des courgettes. Ça te plaît ?");

		assertThat(lu).isPresent();
		assertThat(lu.get().attendu()).isEqualTo("choix");
		assertThat(lu.get().choix()).containsExactly("poivrons", "radis", "courgettes");
		assertThat(lu.get().autre()).isTrue();
	}

	@Test
	void extraitUneListeNumeroteeCommeBoutons() {
		var lu = EnveloppeProjet.recupererProse(
				"precision",
				"Voici des options : 1. Carottes 2. Tomates 3. Radis Lequel préfères-tu ?");

		assertThat(lu).isPresent();
		assertThat(lu.get().attendu()).isEqualTo("choix");
		assertThat(lu.get().choix()).containsExactly("Carottes", "Tomates", "Radis");
	}

	@Test
	void extraitDesOptionsSepareesParPipes() {
		var lu = EnveloppeProjet.recupererProse(
				"precision",
				"Tu hésites ? Voici quelques options : petit | moyen | grand. Quel choix préfères-tu ?");

		assertThat(lu).isPresent();
		assertThat(lu.get().attendu()).isEqualTo("choix");
		assertThat(lu.get().choix()).containsExactly("petit", "moyen", "grand");
	}

	@Test
	void recupereUnPaquetSansEnveloppeDepuisIdeeEtChoix() {
		var paquet = EnveloppeProjet.recupererPaquet(
				"Voici un beau résumé du potager.",
				"faire un petit potager",
				java.util.List.of("brocolis", "tomates"));

		assertThat(paquet).isPresent();
		assertThat(paquet.get().idee()).isEqualTo("faire un petit potager");
		assertThat(paquet.get().choix()).containsExactly("brocolis", "tomates");
		assertThat(paquet.get().resume()).contains("beau résumé");
		assertThat(paquet.get().image()).isFalse();
	}

	@Test
	void litUnPlanSurPlusieursLignes() {
		var plan = EnveloppeProjet.plan("""
				PLAN: 1. Demande de l'aide à un adulte.
				2. Prépare le carton.
				3. Découpe les fenêtres.
				""");

		assertThat(plan).isPresent();
		assertThat(plan.get()).contains("Demande de l'aide");
		assertThat(plan.get()).contains("Découpe les fenêtres");
	}

	@Test
	void recupereUnPlanSansLabel() {
		var plan = EnveloppeProjet.recupererPlan(
				"1. Prépare le matériel avec un adulte.\n2. Dessine ton idée.\n3. Construis étape par étape.");

		assertThat(plan).isPresent();
		assertThat(plan.get()).contains("Prépare le matériel");
	}

	@Test
	void refuseUnPlanQuiFuitLEnveloppe() {
		assertThat(EnveloppeProjet.recupererPlan(
				"Quel matériau ? ATTENDU: choix CHOIX: bois | carton")).isEmpty();
	}
}
