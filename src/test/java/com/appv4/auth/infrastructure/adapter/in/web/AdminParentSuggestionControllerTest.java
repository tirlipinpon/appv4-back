package com.appv4.auth.infrastructure.adapter.in.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import com.appv4.auth.infrastructure.adapter.out.jwt.JjwtTokenAdapter;

/** Requêtes HTTP authentifiées sur une base PostgreSQL de test ; chaque scénario est annulé. */
@SpringBootTest(properties = {
		"appv4.jwt.secret=back63-test-only-key-at-least-32-bytes",
		"spring.datasource.hikari.maximum-pool-size=2"
})
@AutoConfigureMockMvc
@ActiveProfiles("persistence-test")
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@EnabledIfEnvironmentVariable(named = "APPV4_PERSISTENCE_TEST_URL", matches = ".+")
@Transactional
class AdminParentSuggestionControllerTest {
	private static final String PATH = "/api/int/admin/parents/suggestions";
	@Autowired MockMvc mvc;
	@Autowired JdbcTemplate jdbc;
	@Autowired JjwtTokenAdapter tokens;

	@DynamicPropertySource
	static void database(DynamicPropertyRegistry registry) {
		registry.add("spring.datasource.url", () -> System.getenv("APPV4_PERSISTENCE_TEST_URL"));
		registry.add("spring.datasource.username", () -> System.getenv().getOrDefault("APPV4_PERSISTENCE_TEST_USER", "appv4"));
		registry.add("spring.datasource.password", () -> System.getenv().getOrDefault("APPV4_PERSISTENCE_TEST_PASSWORD", "appv4"));
	}

	@Test
	void findsOnlyParentsByFoldedDisplayNameSubstring() throws Exception {
		long parent = account("Alice Müller", "alice@example.test", "parent");
		account("Paul Müller", "prof@example.test", "teacher");
		account("Différent", "muller@example.test", "parent");
		mvc.perform(get(PATH).param("query", "  uLL  ").header("Authorization", bearer("admin")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(1))
				.andExpect(jsonPath("$[0].parentUserId").value(parent))
				.andExpect(jsonPath("$[0].displayName").value("Alice Müller"))
				.andExpect(jsonPath("$[0].email").value("alice@example.test"));
	}

	@Test
	void ordersByDisplayNameThenIdBeforeLimitingToTwenty() throws Exception {
		long firstTie = account("ZZ Ticket", "z1@example.test", "parent");
		account("ZZ Ticket", "z2@example.test", "parent");
		for (int i = 18; i >= 0; i--) {
			account("AA Ticket %02d".formatted(i), "a" + i + "@example.test", "parent");
		}
		mvc.perform(get(PATH).param("query", "ticket").header("Authorization", bearer("admin")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(20))
				.andExpect(jsonPath("$[0].displayName").value("AA Ticket 00"))
				.andExpect(jsonPath("$[18].displayName").value("AA Ticket 18"))
				.andExpect(jsonPath("$[19].parentUserId").value(firstTie));
	}

	@Test
	void returnsAnEmptyArrayForBlankOrUnmatchedLiteralInput() throws Exception {
		account("Alice", "alice@example.test", "parent");
		String token = bearer("admin");
		for (String query : List.of("", "  \t ", "Introuvable", "%", "_")) {
			mvc.perform(get(PATH).param("query", query).header("Authorization", token))
					.andExpect(status().isOk())
					.andExpect(jsonPath("$.length()").value(0));
		}
	}

	@Test
	void requiresAuthenticationAndChecksAdminEvenForBlankInput() throws Exception {
		mvc.perform(get(PATH).param("query", "alice")).andExpect(status().isUnauthorized());
		mvc.perform(get(PATH).param("query", "  ").header("Authorization", bearer("parent")))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value("FORBIDDEN"));
	}

	private String bearer(String role) {
		String email = role + "@example.test";
		long id = account("Appelant", email, role);
		return "Bearer " + tokens.encode(id, email, null, List.of(), false, 0).token();
	}

	private long account(String name, String email, String role) {
		long id = jdbc.queryForObject("insert into back_users (email, display_name) values (?, ?) returning id",
				Long.class, email, name);
		jdbc.update("insert into back_user_roles (user_id, role) values (?, ?)", id, role);
		return id;
	}
}
