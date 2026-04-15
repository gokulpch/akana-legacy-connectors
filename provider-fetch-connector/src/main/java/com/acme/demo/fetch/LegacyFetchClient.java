/*
 * Spring Boot Application: provider-fetch-service
 * File:         src/main/java/com/acme/demo/fetch/LegacyFetchClient.java
 * Invariants:   INV-PF-01, INV-PF-04
 * NOT FOR PRODUCTION - synthetic demo asset for ATX showcase.
 */
package com.acme.demo.fetch;

import com.acme.demo.fetch.config.ProviderFetchProperties;
import com.acme.demo.fetch.model.FetchRequest;
import com.acme.demo.fetch.model.FetchResponse;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

/**
 * Modernized HTTP client for provider data fetch.
 * INV-PF-01: Implements TWO separate methods for the same logical operation (PUT and POST).
 * INV-PF-04: Returns raw ISO-8601 expiresIn string without parsing.
 * Uses java.net.http.HttpClient (Java 17+) and Jackson for JSON parsing.
 */
@Component
public class LegacyFetchClient {

    private static final Logger log = LoggerFactory.getLogger(LegacyFetchClient.class);

    private final ProviderFetchProperties properties;
    private final HttpClient httpClient;
    private final ObjectMapper objectMapper;

    public LegacyFetchClient(ProviderFetchProperties properties) {
        this.properties = properties;
        this.objectMapper = new ObjectMapper();
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(properties.getTimeoutMillis()))
                .build();
        log.info("LegacyFetchClient initialized with endpoint: {}", properties.getEndpoints().getFetch());
    }

    /**
     * INV-PF-01: Shape A - Fetch via PUT with query parameters.
     * This method MUST remain separate from fetchViaPost() — they are provider-defined API shapes.
     */
    public FetchResponse fetchViaPut(FetchRequest request) throws Exception {
        log.info("[AUDIT] LegacyFetchClient.fetchViaPut() starting: {}", request);

        String fetchEndpoint = properties.getEndpoints().getFetch();

        // Build URL with query parameters
        String url = fetchEndpoint
                + "?account=" + request.getAccount()
                + "&region=" + request.getRegion()
                + "&brandID=" + request.getBrandID();

        HttpRequest httpRequest = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(Duration.ofMillis(properties.getTimeoutMillis()))
                .header("Accept", "application/json")
                .PUT(HttpRequest.BodyPublishers.noBody())
                .build();

        HttpResponse<String> response = httpClient.send(httpRequest, HttpResponse.BodyHandlers.ofString());
        log.info("[AUDIT] PUT response code: {}", response.statusCode());

        if (response.statusCode() != 200) {
            throw new Exception("Fetch failed with status: " + response.statusCode());
        }

        return parseResponse(response.body());
    }

    /**
     * INV-PF-01: Shape B - Fetch via POST with JSON body.
     * This method MUST remain separate from fetchViaPut() — they are provider-defined API shapes.
     */
    public FetchResponse fetchViaPost(FetchRequest request) throws Exception {
        log.info("[AUDIT] LegacyFetchClient.fetchViaPost() starting: {}", request);

        String fetchEndpoint = properties.getEndpoints().getFetch();

        // Build JSON body using Jackson (replaces StringBuffer concatenation)
        String jsonBody = objectMapper.writeValueAsString(Map.of(
                "account", request.getAccount(),
                "region", request.getRegion(),
                "brandID", request.getBrandID()
        ));

        HttpRequest httpRequest = HttpRequest.newBuilder()
                .uri(URI.create(fetchEndpoint))
                .timeout(Duration.ofMillis(properties.getTimeoutMillis()))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(jsonBody))
                .build();

        HttpResponse<String> response = httpClient.send(httpRequest, HttpResponse.BodyHandlers.ofString());
        log.info("[AUDIT] POST response code: {}", response.statusCode());

        if (response.statusCode() != 200) {
            throw new Exception("Fetch failed with status: " + response.statusCode());
        }

        return parseResponse(response.body());
    }

    /**
     * Parse JSON response using Jackson (replaces crude indexOf-based parsing).
     * INV-PF-04: Extract expiresIn as raw ISO-8601 string.
     */
    private FetchResponse parseResponse(String responseBody) throws Exception {
        JsonNode jsonNode = objectMapper.readTree(responseBody);

        String cacheKey = null;
        String expiresIn = null;
        Map<String, Object> payload = new HashMap<>();

        if (jsonNode.has("cacheKey")) {
            cacheKey = jsonNode.get("cacheKey").asText();
        }
        // INV-PF-04: Extract raw ISO-8601 timestamp string
        if (jsonNode.has("expiresIn")) {
            expiresIn = jsonNode.get("expiresIn").asText();
        }
        if (jsonNode.has("data")) {
            payload.put("data", jsonNode.get("data").toString());
        }

        FetchResponse fetchResponse = new FetchResponse(payload, cacheKey, expiresIn);
        log.info("[AUDIT] Parsed response: {}", fetchResponse);

        return fetchResponse;
    }
}
