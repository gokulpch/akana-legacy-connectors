/*
 * Spring Boot Application: provider-fetch-service
 * File:         src/main/java/com/acme/demo/fetch/FetchPolicyHandler.java
 * Invariants:   INV-X-01, INV-X-02, INV-PF-01, INV-PF-02, INV-PF-03, INV-PF-04, INV-PF-05
 * NOT FOR PRODUCTION - synthetic demo asset for ATX showcase.
 */
package com.acme.demo.fetch;

import com.acme.demo.fetch.config.ProviderFetchProperties;
import com.acme.demo.fetch.model.FetchRequest;
import com.acme.demo.fetch.model.FetchResponse;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Main service for provider fetch operations.
 * Orchestrates dual request shapes (INV-PF-01), IP-bound quota (INV-PF-02, INV-PF-03),
 * and ISO timestamp handling (INV-PF-04).
 * References Redis via IpBoundQuotaCache (INV-PF-05).
 */
@Service
public class FetchPolicyHandler implements ProviderFetchService {

    private static final Logger log = LoggerFactory.getLogger(FetchPolicyHandler.class);

    private final ProviderFetchProperties properties;
    private final IpBoundQuotaCache quotaCache;
    private final LegacyFetchClient fetchClient;

    private int timeoutMillis;
    private int rateLimitPerIp;
    private String preferredVerb;

    /**
     * Constructor injection replaces manual instantiation and PolicyXmlReader.
     */
    public FetchPolicyHandler(ProviderFetchProperties properties,
                               IpBoundQuotaCache quotaCache,
                               LegacyFetchClient fetchClient) {
        this.properties = properties;
        this.quotaCache = quotaCache;
        this.fetchClient = fetchClient;
        log.info("FetchPolicyHandler initializing...");
    }

    /**
     * INV-X-01: Read timeout and rate limit from Spring @ConfigurationProperties.
     */
    @PostConstruct
    public void init() {
        log.info("Loading configuration from ProviderFetchProperties...");

        // INV-X-01: Read configuration values (replaces PolicyXmlReader DOM parsing)
        timeoutMillis = properties.getTimeoutMillis();
        rateLimitPerIp = properties.getRateLimit().getPerIpPer24h();
        preferredVerb = properties.getPreferredVerb();

        log.info("Timeout: {}ms", timeoutMillis);
        log.info("Rate limit: {} per IP per 24h", rateLimitPerIp);
        log.info("Preferred HTTP verb: {}", preferredVerb);

        log.info("Initialization complete");
    }

    /**
     * Main request handler.
     * INV-PF-01: Decides PUT vs POST based on preferredVerb.
     * INV-PF-02, INV-PF-03: Enforces IP-bound quota.
     * INV-PF-04: Handles raw ISO timestamp.
     * INV-X-02: Fault mapping on quota exhaustion.
     */
    @Override
    public FetchResponse fetchData(String clientIp, FetchRequest request) throws Exception {
        log.info("[AUDIT] FetchPolicyHandler.fetchData() invoked for IP: {}", clientIp);

        // INV-PF-02, INV-PF-03: Check quota
        if (!quotaCache.tryAcquire(clientIp)) {
            // INV-X-02: Fault mapping - quota exhausted maps to failure
            log.warn("[AUDIT] Request rejected - quota exhausted for IP: {}", clientIp);
            throw new Exception("Rate limit exceeded for IP: " + clientIp);
        }

        // Check cache
        FetchResponse cachedResponse = quotaCache.get(clientIp);
        if (cachedResponse != null) {
            log.info("[AUDIT] Cache hit for IP: {}", clientIp);
            // INV-PF-04: Cached response has raw ISO expiresIn
            log.info("[AUDIT] Cached expiresIn: {}", cachedResponse.getExpiresIn());
            return cachedResponse;
        }

        // INV-PF-01: Decide PUT vs POST
        FetchResponse fetchResponse;
        if ("POST".equalsIgnoreCase(preferredVerb)) {
            log.info("[AUDIT] Using POST shape (INV-PF-01 Shape B)");
            fetchResponse = fetchClient.fetchViaPost(request);
        } else {
            log.info("[AUDIT] Using PUT shape (INV-PF-01 Shape A)");
            fetchResponse = fetchClient.fetchViaPut(request);
        }

        // INV-PF-04: Response contains raw ISO timestamp
        log.info("[AUDIT] Response expiresIn: {}", fetchResponse.getExpiresIn());

        // Cache the response
        quotaCache.recordFetch(clientIp, fetchResponse);

        log.info("[AUDIT] Request handled successfully");
        return fetchResponse;
    }

    /**
     * Cleanup on shutdown.
     */
    @PreDestroy
    public void destroy() {
        log.info("Shutting down...");
    }
}
