/*
 * Spring Boot Application: catalog-sync-service
 * File:         src/main/java/com/acme/demo/catalog/client/SessionHandleClient.java
 * Invariants:   INV-CS-01
 * NOT FOR PRODUCTION - synthetic demo asset for ATX showcase.
 */
package com.acme.demo.catalog.client;

import com.acme.demo.catalog.config.CatalogSyncProperties;
import com.acme.demo.catalog.model.SessionHandle;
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

/**
 * REST client for fetching session handles.
 * INV-CS-01: First step of the two-step chained call.
 * Uses java.net.http.HttpClient (Java 17+) and Jackson for JSON parsing.
 */
@Component
public class SessionHandleClient {

    private static final Logger log = LoggerFactory.getLogger(SessionHandleClient.class);

    private final CatalogSyncProperties properties;
    private final HttpClient httpClient;
    private final ObjectMapper objectMapper;

    public SessionHandleClient(CatalogSyncProperties properties) {
        this.properties = properties;
        this.objectMapper = new ObjectMapper();
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(properties.getTimeoutMillis()))
                .build();
        log.info("SessionHandleClient initialized with endpoint: {}", properties.getEndpoints().getHandle());
    }

    /**
     * INV-CS-01: Fetch session handle from REST endpoint (first step).
     */
    public SessionHandle fetchHandle() throws Exception {
        log.info("[AUDIT] SessionHandleClient.fetchHandle() starting...");

        String handleEndpoint = properties.getEndpoints().getHandle();
        String clientId = properties.getClientId();
        String grantType = properties.getGrantType();

        String body = "grant_type=" + grantType + "&client_id=" + clientId;

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(handleEndpoint))
                .timeout(Duration.ofMillis(properties.getTimeoutMillis()))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();

        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        log.info("[AUDIT] Handle fetch response code: {}", response.statusCode());

        if (response.statusCode() != 200) {
            throw new Exception("Handle fetch failed with status: " + response.statusCode());
        }

        // Parse response with Jackson (replaces crude indexOf-based parsing)
        JsonNode jsonNode = objectMapper.readTree(response.body());

        String handle = null;
        int expiresIn = 3600;

        if (jsonNode.has("handle")) {
            handle = jsonNode.get("handle").asText();
        }
        if (jsonNode.has("expires_in")) {
            expiresIn = jsonNode.get("expires_in").asInt(3600);
        }

        if (handle == null) {
            throw new Exception("No handle returned from endpoint");
        }

        long issuedAt = System.currentTimeMillis();
        long ttlMillis = expiresIn * 1000L;

        SessionHandle sessionHandle = new SessionHandle(handle, issuedAt, ttlMillis);
        log.info("[AUDIT] Session handle fetched: {}", handle);

        return sessionHandle;
    }
}
