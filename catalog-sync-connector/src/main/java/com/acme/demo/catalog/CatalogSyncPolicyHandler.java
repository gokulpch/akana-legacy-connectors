/*
 * Spring Boot Application: catalog-sync-service
 * File:         src/main/java/com/acme/demo/catalog/CatalogSyncPolicyHandler.java
 * Invariants:   INV-X-01, INV-X-02, INV-CS-01, INV-CS-02, INV-CS-03, INV-CS-04, INV-CS-05
 * NOT FOR PRODUCTION - synthetic demo asset for ATX showcase.
 */
package com.acme.demo.catalog;

import com.acme.demo.catalog.cache.HandleCursorCache;
import com.acme.demo.catalog.client.CatalogSoapClient;
import com.acme.demo.catalog.client.SessionHandleClient;
import com.acme.demo.catalog.config.CatalogSyncProperties;
import com.acme.demo.catalog.model.CatalogCursor;
import com.acme.demo.catalog.model.CatalogResponse;
import com.acme.demo.catalog.model.SessionHandle;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Main service for catalog sync operations.
 * Orchestrates the two-step chained call pattern (INV-CS-01) with
 * parent-child cache cascade (INV-CS-04, INV-CS-05).
 * Reads configuration from CatalogSyncProperties (INV-X-01) and enforces fault mapping (INV-X-02).
 */
@Service
public class CatalogSyncPolicyHandler implements CatalogSyncService {

    private static final Logger log = LoggerFactory.getLogger(CatalogSyncPolicyHandler.class);

    private final CatalogSyncProperties properties;
    private final HandleCursorCache cache;
    private final SessionHandleClient handleClient;
    private final CatalogSoapClient soapClient;

    private int timeoutMillis;
    private long parentTtlSeconds;
    private long childTtlSeconds;

    /**
     * Constructor injection replaces manual instantiation and PolicyXmlReader.
     */
    public CatalogSyncPolicyHandler(CatalogSyncProperties properties,
                                     HandleCursorCache cache,
                                     SessionHandleClient handleClient,
                                     CatalogSoapClient soapClient) {
        this.properties = properties;
        this.cache = cache;
        this.handleClient = handleClient;
        this.soapClient = soapClient;
        log.info("CatalogSyncPolicyHandler initializing...");
    }

    /**
     * INV-X-01: Read timeout and TTL configuration from Spring @ConfigurationProperties.
     * INV-CS-04: Validate cascade constraint (child TTL < parent TTL).
     */
    @PostConstruct
    public void init() {
        log.info("Loading configuration from CatalogSyncProperties...");

        // INV-X-01: Read configuration values (replaces PolicyXmlReader DOM parsing)
        timeoutMillis = properties.getTimeoutMillis();
        parentTtlSeconds = properties.getCache().getParentTtlSeconds();
        childTtlSeconds = properties.getCache().getChildTtlSeconds();

        log.info("Timeout: {}ms", timeoutMillis);
        log.info("Parent TTL: {}s", parentTtlSeconds);
        log.info("Child TTL: {}s", childTtlSeconds);

        // INV-CS-04: Validate cascade constraint
        if (childTtlSeconds >= parentTtlSeconds) {
            log.warn("Child TTL ({}) should be < Parent TTL ({}) for proper cascade",
                    childTtlSeconds, parentTtlSeconds);
        }

        log.info("Initialization complete");
    }

    /**
     * Main request handler implementing the two-step chained call (INV-CS-01).
     * INV-CS-02, INV-CS-03: Validates response fields.
     * INV-CS-04: Manages cache cascade.
     * INV-X-02: Enforces fault mapping.
     */
    @Override
    public CatalogResponse syncCatalog() throws Exception {
        log.info("[AUDIT] CatalogSyncPolicyHandler.syncCatalog() invoked");

        // Generate cache key (in real system would come from request context)
        String cacheKey = "session-" + System.currentTimeMillis();

        // INV-CS-01 Step 1: Check cache or fetch session handle
        SessionHandle handle = cache.getHandle(cacheKey);
        if (handle == null) {
            log.info("Cache miss, fetching new session handle");
            handle = handleClient.fetchHandle();

            if (handle == null) {
                throw new Exception("Failed to fetch session handle");
            }

            // Store with parent TTL from policy
            handle.setTtlMillis(parentTtlSeconds * 1000L);
            cache.putHandle(cacheKey, handle);
        } else {
            log.info("Cache hit for session handle");
        }

        // INV-CS-01 Step 2: Call SOAP service with handle
        CatalogResponse catalogResponse = soapClient.startCatalogSessionWithHandle(handle.getHandle());

        // INV-CS-02: Verify success via responseCode == 0
        if (!catalogResponse.isSuccess()) {
            // INV-X-02: Fault mapping - non-zero code maps to failure
            log.warn("[AUDIT] Catalog service returned failure: {}", catalogResponse.getResponseCode());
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

        log.info("[AUDIT] Request handled successfully");
        log.info("[AUDIT] Response - handle: {}, locale: {}, newAlert: {}",
                catalogResponse.getHandle(), catalogResponse.getLocale(), catalogResponse.isNewAlert());

        return catalogResponse;
    }

    /**
     * Cleanup on shutdown.
     */
    @PreDestroy
    public void destroy() {
        log.info("Shutting down...");
        if (cache != null) {
            cache.clear();
        }
    }
}
