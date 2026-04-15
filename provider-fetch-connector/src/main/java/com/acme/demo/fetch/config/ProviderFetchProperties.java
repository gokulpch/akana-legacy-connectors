/*
 * Spring Boot Application: provider-fetch-service
 * File:         src/main/java/com/acme/demo/fetch/config/ProviderFetchProperties.java
 * Replaces:     PolicyXmlReader.java (DOM parsing of WS-Policy XML)
 * Invariants:   INV-X-01, INV-X-02, INV-PF-02
 * NOT FOR PRODUCTION - synthetic demo asset for ATX showcase.
 */
package com.acme.demo.fetch.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Type-safe configuration properties for the Provider Fetch service.
 * Replaces PolicyXmlReader DOM parsing of WS-Policy XML (INV-X-01).
 * Values must match the original provider-fetch.xml exactly.
 */
@ConfigurationProperties(prefix = "provider-fetch")
public class ProviderFetchProperties {

    /**
     * INV-X-01: HTTP timeout in milliseconds (from lg:timeout millis="30000").
     */
    private int timeoutMillis = 30000;

    /**
     * INV-PF-02: Rate limit configuration.
     */
    private RateLimit rateLimit = new RateLimit();

    /**
     * INV-X-02: Fault mapping configuration.
     */
    private FaultMapping faultMapping = new FaultMapping();

    /**
     * Endpoint URLs.
     */
    private Endpoints endpoints = new Endpoints();

    /**
     * INV-PF-01: Preferred HTTP verb for fetch requests (PUT or POST).
     */
    private String preferredVerb = "PUT";

    // Getters and setters

    public int getTimeoutMillis() {
        return timeoutMillis;
    }

    public void setTimeoutMillis(int timeoutMillis) {
        this.timeoutMillis = timeoutMillis;
    }

    public RateLimit getRateLimit() {
        return rateLimit;
    }

    public void setRateLimit(RateLimit rateLimit) {
        this.rateLimit = rateLimit;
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

    public String getPreferredVerb() {
        return preferredVerb;
    }

    public void setPreferredVerb(String preferredVerb) {
        this.preferredVerb = preferredVerb;
    }

    /**
     * INV-PF-02: Per-IP rate limit configuration.
     */
    public static class RateLimit {

        /**
         * Maximum fetches per IP per 24-hour rolling window (from lg:rateLimit perIpPer24h="24").
         */
        private int perIpPer24h = 24;

        public int getPerIpPer24h() {
            return perIpPer24h;
        }

        public void setPerIpPer24h(int perIpPer24h) {
            this.perIpPer24h = perIpPer24h;
        }
    }

    /**
     * INV-X-02: Fault mapping rules.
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
     * Endpoint URLs for provider fetch.
     */
    public static class Endpoints {

        /**
         * Provider fetch endpoint URL.
         */
        private String fetch = "http://provider.example.acme/data/v1/fetch";

        public String getFetch() {
            return fetch;
        }

        public void setFetch(String fetch) {
            this.fetch = fetch;
        }
    }
}
