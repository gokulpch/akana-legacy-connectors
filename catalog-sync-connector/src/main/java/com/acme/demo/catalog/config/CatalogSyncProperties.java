/*
 * Spring Boot Application: catalog-sync-service
 * File:         src/main/java/com/acme/demo/catalog/config/CatalogSyncProperties.java
 * Replaces:     PolicyXmlReader.java (DOM parsing of WS-Policy XML)
 * Invariants:   INV-X-01, INV-X-02, INV-CS-04
 * NOT FOR PRODUCTION - synthetic demo asset for ATX showcase.
 */
package com.acme.demo.catalog.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Type-safe configuration properties for the Catalog Sync service.
 * Replaces PolicyXmlReader DOM parsing of WS-Policy XML (INV-X-01).
 * Values must match the original catalog-sync.xml exactly.
 */
@ConfigurationProperties(prefix = "catalog-sync")
public class CatalogSyncProperties {

    /**
     * INV-X-01: HTTP timeout in milliseconds (from lg:timeout millis="30000").
     */
    private int timeoutMillis = 30000;

    /**
     * Cache configuration (INV-CS-04: parent-child TTL cascade).
     */
    private Cache cache = new Cache();

    /**
     * INV-X-02: Fault mapping configuration.
     */
    private FaultMapping faultMapping = new FaultMapping();

    /**
     * Endpoint URLs (INV-CS-01: chained two-step call endpoints).
     */
    private Endpoints endpoints = new Endpoints();

    /**
     * Client credentials for handle request.
     */
    private String clientId = "catalogsync";

    /**
     * Grant type for handle request.
     */
    private String grantType = "session";

    // Getters and setters

    public int getTimeoutMillis() {
        return timeoutMillis;
    }

    public void setTimeoutMillis(int timeoutMillis) {
        this.timeoutMillis = timeoutMillis;
    }

    public Cache getCache() {
        return cache;
    }

    public void setCache(Cache cache) {
        this.cache = cache;
    }

    public FaultMapping getFaultMapping() {
        return faultMapping;
    }

    public void setFaultMapping(FaultMapping faultMapping) {
        this.faultMapping = faultMapping;
    }

    public Endpoints getEndpoints() {
        return endpoints;
    }

    public void setEndpoints(Endpoints endpoints) {
        this.endpoints = endpoints;
    }

    public String getClientId() {
        return clientId;
    }

    public void setClientId(String clientId) {
        this.clientId = clientId;
    }

    public String getGrantType() {
        return grantType;
    }

    public void setGrantType(String grantType) {
        this.grantType = grantType;
    }

    /**
     * INV-CS-04: Cache TTL configuration for parent-child cascade.
     */
    public static class Cache {

        /**
         * Parent handle TTL in seconds (from lg:cacheTtl parentSeconds="3600").
         */
        private long parentTtlSeconds = 3600;

        /**
         * Child cursor TTL in seconds (from lg:cacheTtl childSeconds="900").
         * Must be less than parentTtlSeconds for cascade to work correctly.
         */
        private long childTtlSeconds = 900;

        public long getParentTtlSeconds() {
            return parentTtlSeconds;
        }

        public void setParentTtlSeconds(long parentTtlSeconds) {
            this.parentTtlSeconds = parentTtlSeconds;
        }

        public long getChildTtlSeconds() {
            return childTtlSeconds;
        }

        public void setChildTtlSeconds(long childTtlSeconds) {
            this.childTtlSeconds = childTtlSeconds;
        }
    }

    /**
     * INV-X-02: Fault mapping rules (from lg:faultMapping in WS-Policy XML).
     */
    public static class FaultMapping {

        /**
         * Provider response code that indicates success (from lg:rule providerCode="0" outcome="success").
         */
        private int successCode = 0;

        public int getSuccessCode() {
            return successCode;
        }

        public void setSuccessCode(int successCode) {
            this.successCode = successCode;
        }
    }

    /**
     * INV-CS-01: Endpoint URLs for the two-step chained call.
     */
    public static class Endpoints {

        /**
         * REST endpoint for fetching session handles (step 1).
         */
        private String handle = "http://provider.example.acme/catalog/realms/CATALOGJ/protocol/session-handle/issue";

        /**
         * SOAP endpoint for catalog session (step 2).
         */
        private String soap = "http://provider.example.acme/catalog/soap";

        public String getHandle() {
            return handle;
        }

        public void setHandle(String handle) {
            this.handle = handle;
        }

        public String getSoap() {
            return soap;
        }

        public void setSoap(String soap) {
            this.soap = soap;
        }
    }
}
