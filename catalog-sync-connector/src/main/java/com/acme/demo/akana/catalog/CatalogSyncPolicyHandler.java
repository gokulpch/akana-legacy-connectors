/*
 * Akana Bundle: catalog-sync-connector
 * File:         src/main/java/com/lg/akana/catalog/CatalogSyncPolicyHandler.java
 * Invariants:   INV-X-01, INV-X-02, INV-CS-01, INV-CS-02, INV-CS-03, INV-CS-04, INV-CS-05
 * Smells:       Java8, osgi-scaffolding, verbose-try-catch, manual-nulls, System.out.println
 * NOT FOR PRODUCTION - synthetic demo asset for ATX showcase.
 */
package com.acme.demo.catalog;

import com.akana.policy.PolicyHandler;
import com.acme.demo.catalog.cache.HandleCursorCache;
import com.acme.demo.catalog.client.CatalogSoapClient;
import com.acme.demo.catalog.client.SessionHandleClient;
import com.acme.demo.catalog.model.CatalogCursor;
import com.acme.demo.catalog.model.CatalogResponse;
import com.acme.demo.catalog.model.SessionHandle;
import com.acme.demo.catalog.util.PolicyXmlReader;

/**
 * Main policy handler for catalog sync connector.
 * Orchestrates the two-step chained call pattern (INV-CS-01) with
 * parent-child cache cascade (INV-CS-04, INV-CS-05).
 * Reads policy configuration (INV-X-01) and enforces fault mapping (INV-X-02).
 */
public class CatalogSyncPolicyHandler extends PolicyHandler {

    private PolicyXmlReader policyReader;
    private HandleCursorCache cache;
    private SessionHandleClient handleClient;
    private CatalogSoapClient soapClient;

    private int timeoutMillis;
    private long parentTtlSeconds;
    private long childTtlSeconds;

    public CatalogSyncPolicyHandler() {
        System.out.println("[CatalogSyncPolicyHandler] Initializing...");
    }

    /**
     * INV-X-01: Read timeout and TTL configuration from WS-Policy XML at startup.
     */
    public void init() throws Exception {
        super.init();

        System.out.println("[CatalogSyncPolicyHandler] Loading policy configuration...");

        // INV-X-01: Read policy XML
        policyReader = new PolicyXmlReader();
        timeoutMillis = policyReader.readTimeoutMillis();
        parentTtlSeconds = policyReader.readParentTtlSeconds();
        childTtlSeconds = policyReader.readChildTtlSeconds();

        System.out.println("[CatalogSyncPolicyHandler] Timeout: " + timeoutMillis + "ms");
        System.out.println("[CatalogSyncPolicyHandler] Parent TTL: " + parentTtlSeconds + "s");
        System.out.println("[CatalogSyncPolicyHandler] Child TTL: " + childTtlSeconds + "s");

        // INV-CS-04: Validate cascade constraint
        if (childTtlSeconds >= parentTtlSeconds) {
            System.out.println("[CatalogSyncPolicyHandler] WARNING: Child TTL should be < Parent TTL for proper cascade");
        }

        // INV-CS-05: Initialize hand-rolled cache
        cache = new HandleCursorCache();

        // Initialize clients
        handleClient = new SessionHandleClient();
        soapClient = new CatalogSoapClient();

        System.out.println("[CatalogSyncPolicyHandler] Initialization complete");
    }

    /**
     * Main request handler.
     * INV-CS-01: Orchestrates two-step chained call.
     * INV-CS-02, INV-CS-03: Validates response fields.
     * INV-CS-04: Manages cache cascade.
     */
    public void handleRequest(Object request, Object response) throws Exception {
        System.out.println("[AUDIT] CatalogSyncPolicyHandler.handleRequest() invoked");

        try {
            // Generate cache key (in real system would come from request context)
            String cacheKey = "session-" + System.currentTimeMillis();

            // INV-CS-01 Step 1: Check cache or fetch session handle
            SessionHandle handle = cache.getHandle(cacheKey);
            if (handle == null) {
                System.out.println("[CatalogSyncPolicyHandler] Cache miss, fetching new session handle");
                handle = handleClient.fetchHandle();

                if (handle == null) {
                    throw new Exception("Failed to fetch session handle");
                }

                // Store with parent TTL from policy
                handle.setTtlMillis(parentTtlSeconds * 1000L);
                cache.putHandle(cacheKey, handle);
            } else {
                System.out.println("[CatalogSyncPolicyHandler] Cache hit for session handle");
            }

            // INV-CS-01 Step 2: Call SOAP service with handle
            CatalogResponse catalogResponse = soapClient.startCatalogSessionWithHandle(handle.getHandle());

            // INV-CS-02: Verify success via responseCode == 0
            if (!catalogResponse.isSuccess()) {
                // INV-X-02: Fault mapping - non-zero code maps to failure
                System.out.println("[AUDIT] Catalog service returned failure: " + catalogResponse.getResponseCode());
                throw new Exception("Catalog service failure: code=" + catalogResponse.getResponseCode());
            }

            // INV-CS-03: Verify required fields present
            if (catalogResponse.getHandle() == null || catalogResponse.getLocale() == null) {
                throw new Exception("Response missing required fields (handle, locale, newAlert)");
            }

            // INV-CS-04: Create child cursor and store in cache
            if (catalogResponse.getCursor() != null) {
                CatalogCursor cursor = new CatalogCursor(
                    catalogResponse.getCursor(),
                    handle.getHandle(),
                    System.currentTimeMillis(),
                    childTtlSeconds * 1000L,
                    0
                );
                cache.putCursor(cacheKey, cursor);
            }

            System.out.println("[AUDIT] Request handled successfully");
            System.out.println("[AUDIT] Response - handle: " + catalogResponse.getHandle()
                + ", locale: " + catalogResponse.getLocale()
                + ", newAlert: " + catalogResponse.isNewAlert());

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
        System.out.println("[CatalogSyncPolicyHandler] Shutting down...");
        if (cache != null) {
            cache.clear();
        }
        super.destroy();
    }
}
