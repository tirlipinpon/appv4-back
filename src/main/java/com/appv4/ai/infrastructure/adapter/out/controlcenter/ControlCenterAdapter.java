package com.appv4.ai.infrastructure.adapter.out.controlcenter;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import com.appv4.ai.application.BesoinIaException;
import com.appv4.ai.application.ExecutionCentre;
import com.appv4.ai.application.LienBesoin;
import com.appv4.ai.application.MessageIa;
import com.appv4.ai.application.ModeleCentre;
import com.appv4.ai.application.port.out.ControlCenterPort;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * Client HTTP d'AI Control Center.
 *
 * <p><b>Business :</b> l'app déclare ses besoins et fait partir l'appel. Elle ne garde pas la clé du fournisseur.
 * <p><b>Technique :</b> le jeton Supabase est obtenu côté serveur et n'est pas renvoyé à la page.
 * Une lecture ne supprime aucune fonctionnalité déjà déclarée.
 * <p><b>Métier / flow :</b> adaptateur out appelé par le réglage des besoins et par l'appel d'un besoin.
 */
public class ControlCenterAdapter implements ControlCenterPort {

	static final String INDISPONIBLE = "Control Center est indisponible.";
	static final String SANS_MODELE = "Ce besoin n'a pas de modèle dans Control Center.";

	private final boolean actif;
	private final String appKey;
	private final String supabaseUrl;
	private final String anonKey;
	private final String email;
	private final String password;
	private final int maxTokens;
	private final RestClient api;
	private final RestClient auth;
	private final ObjectMapper json = new ObjectMapper();

	private String token = "";
	private Instant tokenUntil = Instant.EPOCH;

	public ControlCenterAdapter(
			String baseUrl,
			String appKey,
			String supabaseUrl,
			String anonKey,
			String email,
			String password,
			int maxTokens,
			RestClient api,
			RestClient auth) {
		this.appKey = blank(appKey) ? "appv4" : appKey.trim();
		this.supabaseUrl = trim(supabaseUrl);
		this.anonKey = trim(anonKey);
		this.email = trim(email);
		this.password = password == null ? "" : password;
		this.maxTokens = maxTokens < 1 ? 8192 : maxTokens;
		this.api = api;
		this.auth = auth;
		this.actif = !blank(baseUrl)
				&& !this.supabaseUrl.isEmpty()
				&& !this.anonKey.isEmpty()
				&& !this.email.isEmpty()
				&& !this.password.isEmpty();
	}

	@Override
	public boolean actif() {
		return actif;
	}

	@Override
	public void assurerApplication() {
		exigerActif();
		JsonNode apps = lire(get("/api/v1/apps"));
		if (apps.isArray()) {
			for (JsonNode app : apps) {
				if (appKey.equals(app.path("key").asText())) {
					return;
				}
			}
		}
		envoyer("POST", "/api/v1/apps", Map.of("key", appKey, "name", "Appv4"));
	}

	@Override
	public void declarer(String code, String label) {
		exigerActif();
		envoyer(
				"POST",
				"/api/v1/apps/" + appKey + "/features",
				Map.of("key", code, "label", label, "description", label));
	}

	@Override
	public List<ModeleCentre> modeles() {
		exigerActif();
		JsonNode rows = lire(get("/api/v1/catalog/models"));
		List<ModeleCentre> modeles = new ArrayList<>();
		if (!rows.isArray()) {
			return List.of();
		}
		for (JsonNode row : rows) {
			String id = row.path("id").asText("");
			String modelKey = row.path("modelKey").asText("");
			if (id.isBlank() || modelKey.isBlank() || "simulated-quota".equals(modelKey)) {
				continue;
			}
			modeles.add(new ModeleCentre(
					id,
					row.path("providerKey").asText(""),
					modelKey,
					row.path("displayName").asText(modelKey)));
		}
		return List.copyOf(modeles);
	}

	@Override
	public Optional<LienBesoin> lien(String code) {
		exigerActif();
		try {
			JsonNode config = lire(get("/api/v1/apps/" + appKey + "/features/" + code + "/config"));
			String modelId = config.path("primaryModelId").asText("");
			boolean configured = config.path("configured").asBoolean(false) && !modelId.isBlank();
			ModeleCentre modele = configured ? modele(modelId) : null;
			return Optional.of(new LienBesoin(
					code,
					configured ? modelId : "",
					modele == null ? "" : modele.providerKey(),
					modele == null ? "" : modele.modelKey(),
					configured && modele != null));
		} catch (BesoinIaException ex) {
			if (ex.code() == BesoinIaException.Code.NOT_FOUND || SANS_MODELE.equals(ex.getMessage())) {
				return Optional.empty();
			}
			throw ex;
		}
	}

	@Override
	public void choisir(String code, String modelId) {
		exigerActif();
		envoyer(
				"PUT",
				"/api/v1/apps/" + appKey + "/features/" + code + "/config",
				Map.of("primaryModelId", modelId));
	}

	@Override
	public ExecutionCentre executer(String code, String requestId, List<MessageIa> messages) {
		exigerActif();
		List<Map<String, String>> tours = messages.stream()
				.map(message -> Map.of("role", message.role(), "content", message.texte()))
				.toList();
		JsonNode body = lire(envoyer(
				"POST",
				"/api/v1/ai/execute",
				Map.of(
						"appId", appKey,
						"featureKey", code,
						"requestId", requestId,
						"payload", Map.of("messages", tours, "max_tokens", maxTokens))));
		String texte = body.path("content").asText("");
		if (texte.isBlank()) {
			throw new BesoinIaException(INDISPONIBLE);
		}
		String model = body.path("modelActual").asText(body.path("modelRequested").asText(""));
		return new ExecutionCentre(
				"",
				model,
				texte,
				entier(body, "tokensInput"),
				entier(body, "tokensOutput"));
	}

	private ModeleCentre modele(String modelId) {
		return modeles().stream().filter(item -> modelId.equals(item.id())).findFirst().orElse(null);
	}

	private String get(String path) {
		try {
			return api.get()
					.uri(path)
					.header("Authorization", "Bearer " + jeton())
					.retrieve()
					.body(String.class);
		} catch (RestClientResponseException ex) {
			throw erreur(ex);
		} catch (RuntimeException ex) {
			throw new BesoinIaException(INDISPONIBLE);
		}
	}

	private String envoyer(String method, String path, Object body) {
		try {
			RestClient.RequestBodySpec request = api.method(org.springframework.http.HttpMethod.valueOf(method))
					.uri(path)
					.header("Authorization", "Bearer " + jeton())
					.contentType(new MediaType(MediaType.APPLICATION_JSON, java.nio.charset.StandardCharsets.UTF_8));
			return request.body(body).retrieve().body(String.class);
		} catch (RestClientResponseException ex) {
			throw erreur(ex);
		} catch (RuntimeException ex) {
			throw new BesoinIaException(INDISPONIBLE);
		}
	}

	private synchronized String jeton() {
		if (!token.isBlank() && Instant.now().isBefore(tokenUntil)) {
			return token;
		}
		try {
			String body = auth.post()
					.uri("/auth/v1/token?grant_type=password")
					.header("apikey", anonKey)
					.contentType(MediaType.APPLICATION_JSON)
					.body(Map.of("email", email, "password", password))
					.retrieve()
					.body(String.class);
			JsonNode node = json.readTree(body == null ? "" : body);
			String access = node.path("access_token").asText("");
			if (access.isBlank()) {
				throw new BesoinIaException(INDISPONIBLE);
			}
			int seconds = node.path("expires_in").asInt(3600);
			token = access;
			tokenUntil = Instant.now().plusSeconds(Math.max(60, seconds - 60));
			return token;
		} catch (BesoinIaException ex) {
			throw ex;
		} catch (Exception ex) {
			throw new BesoinIaException(INDISPONIBLE);
		}
	}

	private JsonNode lire(String body) {
		try {
			return json.readTree(body == null || body.isBlank() ? "{}" : body);
		} catch (Exception ex) {
			throw new BesoinIaException(INDISPONIBLE);
		}
	}

	private BesoinIaException erreur(RestClientResponseException ex) {
		String message = message(ex.getResponseBodyAsString());
		if (ex.getStatusCode().value() == 409 && message.toLowerCase().contains("sans modele")) {
			return new BesoinIaException(SANS_MODELE);
		}
		if (ex.getStatusCode().value() == 404) {
			return new BesoinIaException(message.isBlank() ? INDISPONIBLE : message, BesoinIaException.Code.NOT_FOUND);
		}
		return new BesoinIaException(message.isBlank() ? INDISPONIBLE : message);
	}

	private String message(String body) {
		try {
			JsonNode node = json.readTree(body == null ? "" : body);
			String error = node.path("error").asText("");
			return error.isBlank() ? node.path("message").asText("") : error;
		} catch (Exception ex) {
			return "";
		}
	}

	private void exigerActif() {
		if (!actif) {
			throw new BesoinIaException(INDISPONIBLE);
		}
	}

	private static Integer entier(JsonNode node, String field) {
		JsonNode value = node.path(field);
		return value.isNumber() ? value.asInt() : null;
	}

	private static boolean blank(String value) {
		return value == null || value.isBlank();
	}

	private static String trim(String value) {
		return value == null ? "" : value.trim();
	}
}
