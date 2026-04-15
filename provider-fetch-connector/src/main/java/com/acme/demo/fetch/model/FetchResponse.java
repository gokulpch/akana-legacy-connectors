/*
 * Spring Boot Application: provider-fetch-service
 * File:         src/main/java/com/acme/demo/fetch/model/FetchResponse.java
 * Invariants:   INV-PF-04
 * NOT FOR PRODUCTION - synthetic demo asset for ATX showcase.
 */
package com.acme.demo.fetch.model;

import java.util.Map;

/**
 * Response model for provider data fetch.
 * INV-PF-04: expiresIn is stored as raw ISO-8601 String (not parsed Date).
 */
public class FetchResponse {

    private Map<String, Object> payload;
    private String cacheKey;

    // INV-PF-04: ISO-8601 timestamp as STRING (e.g. "2026-04-20T13:13:15.686Z")
    private String expiresIn;

    public FetchResponse() {
    }

    public FetchResponse(Map<String, Object> payload, String cacheKey, String expiresIn) {
        this.payload = payload;
        this.cacheKey = cacheKey;
        this.expiresIn = expiresIn;
    }

    public Map<String, Object> getPayload() {
        return payload;
    }

    public void setPayload(Map<String, Object> payload) {
        this.payload = payload;
    }

    public String getCacheKey() {
        return cacheKey;
    }

    public void setCacheKey(String cacheKey) {
        this.cacheKey = cacheKey;
    }

    public String getExpiresIn() {
        return expiresIn;
    }

    public void setExpiresIn(String expiresIn) {
        this.expiresIn = expiresIn;
    }

    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder();
        sb.append("FetchResponse{");
        sb.append("cacheKey='").append(cacheKey).append('\'');
        sb.append(", expiresIn='").append(expiresIn).append('\'');
        sb.append(", payload=").append(payload != null ? payload.size() + " entries" : "null");
        sb.append('}');
        return sb.toString();
    }
}
