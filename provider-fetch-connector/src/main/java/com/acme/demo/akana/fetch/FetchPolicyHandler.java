/*
 * Akana Bundle: provider-fetch-connector
 * File:         src/main/java/com/lg/akana/fetch/FetchPolicyHandler.java
 * Invariants:   INV-X-01, INV-X-02, INV-PF-01, INV-PF-02, INV-PF-03, INV-PF-04, INV-PF-05
 * Smells:       Java8, osgi-scaffolding, verbose-try-catch, manual-nulls, System.out.println
 * NOT FOR PRODUCTION - synthetic demo asset for ATX showcase.
 */
package com.acme.demo.fetch;

import com.akana.policy.PolicyHandler;
import com.acme.demo.fetch.model.FetchRequest;
import com.acme.demo.fetch.model.FetchResponse;
import com.acme.demo.fetch.util.PolicyXmlReader;

import java.io.InputStream;
import java.util.Properties;

/**
 * Main policy handler for provider fetch connector.
 * Orchestrates dual request shapes (INV-PF-01), IP-bound quota (INV-PF-02, INV-PF-03),
 * and ISO timestamp handling (INV-PF-04).
 * References Jedis via IpBoundQuotaCache (INV-PF-05).
 */
public class FetchPolicyHandler extends PolicyHandler {

    private PolicyXmlReader policyReader;
    private IpBoundQuotaCache quotaCache;
    private LegacyFetchClient fetchClient;

    private int timeoutMillis;
    private int rateLimitPerIp;
    private String preferredVerb; // PUT or POST - INV-PF-01

    public FetchPolicyHandler() {
        System.out.println("[FetchPolicyHandler] Initializing...");
    }

    /**
     * INV-X-01: Read timeout and rate limit from WS-Policy XML at startup.
     */
    public void init() throws Exception {
        super.init();

        System.out.println("[FetchPolicyHandler] Loading policy configuration...");

        // INV-X-01: Read policy XML
        policyReader = new PolicyXmlReader();
        timeoutMillis = policyReader.readTimeoutMillis();
        rateLimitPerIp = policyReader.readRateLimitPerIp();

        System.out.println("[FetchPolicyHandler] Timeout: " + timeoutMillis + "ms");
        System.out.println("[FetchPolicyHandler] Rate limit: " + rateLimitPerIp + " per IP per 24h");

        // Load preferred verb from config
        loadPreferredVerb();

        // INV-PF-02, INV-PF-03, INV-PF-05: Initialize quota cache
        quotaCache = new IpBoundQuotaCache(rateLimitPerIp);

        // INV-PF-01: Initialize fetch client (supports both PUT and POST)
        fetchClient = new LegacyFetchClient();

        System.out.println("[FetchPolicyHandler] Initialization complete");
    }

    private void loadPreferredVerb() {
        InputStream is = null;
        try {
            is = this.getClass().getResourceAsStream("/config.properties");
            if (is == null) {
                System.out.println("[FetchPolicyHandler] WARN: config.properties not found, defaulting to PUT");
                this.preferredVerb = "PUT";
                return;
            }

            Properties props = new Properties();
            props.load(is);

            this.preferredVerb = props.getProperty("fetch.preferred.verb", "PUT");
            System.out.println("[FetchPolicyHandler] Preferred HTTP verb: " + preferredVerb);

        } catch (Exception e) {
            System.out.println("[FetchPolicyHandler] ERROR loading preferred verb: " + e.getMessage());
            this.preferredVerb = "PUT";
        } finally {
            if (is != null) {
                try {
                    is.close();
                } catch (Exception e) {
                    // ignore
                }
            }
        }
    }

    /**
     * Main request handler.
     * INV-PF-01: Decides PUT vs POST based on preferredVerb.
     * INV-PF-02, INV-PF-03: Enforces IP-bound quota.
     * INV-PF-04: Handles raw ISO timestamp.
     */
    public void handleRequest(Object request, Object response) throws Exception {
        System.out.println("[AUDIT] FetchPolicyHandler.handleRequest() invoked");

        try {
            // Extract client IP (in real system would come from request context)
            String clientIp = "192.168.1.100"; // mock

            // INV-PF-02, INV-PF-03: Check quota
            if (!quotaCache.tryAcquire(clientIp)) {
                // INV-X-02: Fault mapping - quota exhausted maps to failure
                System.out.println("[AUDIT] Request rejected - quota exhausted for IP: " + clientIp);
                throw new Exception("Rate limit exceeded for IP: " + clientIp);
            }

            // Check cache
            FetchResponse cachedResponse = quotaCache.get(clientIp);
            if (cachedResponse != null) {
                System.out.println("[AUDIT] Cache hit for IP: " + clientIp);
                // INV-PF-04: Cached response has raw ISO expiresIn
                System.out.println("[AUDIT] Cached expiresIn: " + cachedResponse.getExpiresIn());
                return;
            }

            // Mock request
            FetchRequest fetchRequest = new FetchRequest("ACCT001", "US-EAST", "BRAND-X");

            // INV-PF-01: Decide PUT vs POST
            FetchResponse fetchResponse;
            if ("POST".equalsIgnoreCase(preferredVerb)) {
                System.out.println("[AUDIT] Using POST shape (INV-PF-01 Shape B)");
                fetchResponse = fetchClient.fetchViaPost(fetchRequest);
            } else {
                System.out.println("[AUDIT] Using PUT shape (INV-PF-01 Shape A)");
                fetchResponse = fetchClient.fetchViaPut(fetchRequest);
            }

            // INV-PF-04: Response contains raw ISO timestamp
            System.out.println("[AUDIT] Response expiresIn: " + fetchResponse.getExpiresIn());

            // Cache the response
            quotaCache.recordFetch(clientIp, fetchResponse);

            System.out.println("[AUDIT] Request handled successfully");

        } catch (Exception e) {
            System.out.println("[AUDIT] ERROR in handleRequest: " + e.getMessage());
            e.printStackTrace();
            throw e;
        }
    }

    /**
     * Cleanup on shutdown.
     */
    public void destroy() {
        System.out.println("[FetchPolicyHandler] Shutting down...");
        super.destroy();
    }
}
