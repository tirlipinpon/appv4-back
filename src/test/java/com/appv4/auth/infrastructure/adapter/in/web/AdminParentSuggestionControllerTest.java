package com.appv4.auth.infrastructure.adapter.in.web;

import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import com.appv4.auth.application.port.out.ActiveRolePort;
import com.appv4.auth.application.port.out.AdminParentSuggestionPort;
import com.appv4.auth.application.port.out.AdminParentSuggestionPort.ParentRow;
import com.appv4.auth.infrastructure.adapter.out.jwt.JjwtTokenAdapter;

/**
 * HTTP suggestions parents admin (BACK-63).
 *
 * <p>Ne pas {@code reset} les mocks partagés {@code ActiveRolePort} /
 * {@code AuthUserAccountPort} : le filtre JWT des autres tests web en dépend.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AdminParentSuggestionControllerTest {

	private static final String PATH = "/api/int/admin/parents/suggestions";

	@Autowired
	private MockMvc mockMvc;
	@Autowired
	private JjwtTokenAdapter tokens;
	@Autowired
	private ActiveRolePort activeRolePort;
	@Autowired
	private AdminParentSuggestionPort parents;

	@BeforeEach
	void setUp() {
		reset(parents);
		when(activeRolePort.hasAdminRole(1L)).thenReturn(true);
		when(activeRolePort.hasAdminRole(2L)).thenReturn(false);
	}

	@AfterEach
	void restoreSharedAdminStub() {
		when(activeRolePort.hasAdminRole(anyLong())).thenReturn(false);
	}

	@Test
	void adminReceivesFoldedDisplayNameMatches() throws Exception {
		when(parents.orderedParents()).thenReturn(Stream.of(
				new ParentRow(10L, "Alice Müller", "alice@example.test"),
				new ParentRow(12L, "Différent", "muller@example.test")));

		mockMvc.perform(get(PATH).param("query", "  ÜLL  ").header(HttpHeaders.AUTHORIZATION, bearer(1L)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(1))
				.andExpect(jsonPath("$[0].parentUserId").value(10))
				.andExpect(jsonPath("$[0].displayName").value("Alice Müller"))
				.andExpect(jsonPath("$[0].email").value("alice@example.test"));
	}

	@Test
	void blankQueryReturnsEmptyWithoutScanning() throws Exception {
		mockMvc.perform(get(PATH).param("query", "   ").header(HttpHeaders.AUTHORIZATION, bearer(1L)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(0));
		verifyNoInteractions(parents);
	}

	@Test
	void nonAdminIsForbidden() throws Exception {
		mockMvc.perform(get(PATH).param("query", "a").header(HttpHeaders.AUTHORIZATION, bearer(2L)))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.message").value("Réservé à l'admin."));
		verifyNoInteractions(parents);
	}

	@Test
	void missingTokenIsUnauthorized() throws Exception {
		mockMvc.perform(get(PATH).param("query", "a")).andExpect(status().isUnauthorized());
		verifyNoInteractions(parents);
	}

	private String bearer(long userId) {
		return "Bearer " + tokens.encode(userId, "admin@example.test", null, List.of(), false, 0).token();
	}
}
