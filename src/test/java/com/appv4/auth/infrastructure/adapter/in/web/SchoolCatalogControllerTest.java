package com.appv4.auth.infrastructure.adapter.in.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import com.appv4.auth.infrastructure.adapter.out.jwt.JjwtTokenAdapter;

/** Catalogue École over HTTP; the test profile has an empty directory and no Google key. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SchoolCatalogControllerTest {

	private static final String ADDRESS = """
			{"country":"Belgique","addressLines":["Rue de l'Hôtel des Monnaies, 1060 Saint-Gilles"],"confirmed":false}
			""";

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private JjwtTokenAdapter tokens;

	@Test
	void parentAndTeacherReadTheDirectoryCountriesAndAnEmptyDirectoryGivesNone() throws Exception {
		for (String role : List.of("parent", "teacher")) {
			mockMvc.perform(get("/api/int/schools/countries").header(HttpHeaders.AUTHORIZATION, bearer(role)))
					.andExpect(status().isOk())
					.andExpect(jsonPath("$.countries").isArray())
					.andExpect(jsonPath("$.countries").isEmpty());
		}
	}

	@Test
	void countriesAreClosedToVisitorsAndToATokenWithoutParentOrTeacherSpace() throws Exception {
		mockMvc.perform(get("/api/int/schools/countries")).andExpect(status().isUnauthorized());
		String noSpace = "Bearer " + tokens.encode(9L, "admin@example.com", null, List.of(), false, 0).token();
		mockMvc.perform(get("/api/int/schools/countries").header(HttpHeaders.AUTHORIZATION, noSpace))
				.andExpect(status().isForbidden());
	}

	@Test
	void addressMatchWithoutGoogleKeySaysUnavailableAndProposesNoSchool() throws Exception {
		mockMvc.perform(post("/api/int/schools/address-matches")
						.header(HttpHeaders.AUTHORIZATION, bearer("parent"))
						.contentType(MediaType.APPLICATION_JSON)
						.content(ADDRESS))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("UNAVAILABLE"))
				.andExpect(jsonPath("$.schools").isEmpty());
	}

	@Test
	void addressMatchIsClosedToVisitorsAndRejectsAnEmptyAddress() throws Exception {
		mockMvc.perform(post("/api/int/schools/address-matches")
						.contentType(MediaType.APPLICATION_JSON).content(ADDRESS))
				.andExpect(status().isUnauthorized());
		mockMvc.perform(post("/api/int/schools/address-matches")
						.header(HttpHeaders.AUTHORIZATION, bearer("teacher"))
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"country\":\"Belgique\",\"addressLines\":[],\"confirmed\":false}"))
				.andExpect(status().isBadRequest());
	}

	private String bearer(String activeRole) {
		return "Bearer " + tokens.encode(9L, "adulte@example.com", activeRole, List.of(activeRole), false, 0).token();
	}
}
