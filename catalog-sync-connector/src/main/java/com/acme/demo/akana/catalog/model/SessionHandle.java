/*
 * Akana Bundle: catalog-sync-connector
 * File:         src/main/java/com/lg/akana/catalog/model/SessionHandle.java
 * Invariants:   INV-CS-01, INV-CS-04
 * Smells:       Java8, raw-types, verbose-getters-setters, manual-nulls
 * NOT FOR PRODUCTION - synthetic demo asset for ATX showcase.
 */
package com.acme.demo.catalog.model;

/**
 * Represents a catalog session handle obtained from the first step
 * of the chained REST call (INV-CS-01). Subject to parent TTL in
 * the cache cascade (INV-CS-04).
 */
public class SessionHandle {

    private String handle;
    private long issuedAtMillis;
    private long ttlMillis;

    public SessionHandle() {
    }

    public SessionHandle(String handle, long issuedAtMillis, long ttlMillis) {
        this.handle = handle;
        this.issuedAtMillis = issuedAtMillis;
        this.ttlMillis = ttlMillis;
    }

    public String getHandle() {
        return handle;
    }

    public void setHandle(String handle) {
        this.handle = handle;
    }

    public long getIssuedAtMillis() {
        return issuedAtMillis;
    }

    public void setIssuedAtMillis(long issuedAtMillis) {
        this.issuedAtMillis = issuedAtMillis;
    }

    public long getTtlMillis() {
        return ttlMillis;
    }

    public void setTtlMillis(long ttlMillis) {
        this.ttlMillis = ttlMillis;
    }

    public boolean isExpired() {
        long now = System.currentTimeMillis();
        return (now - issuedAtMillis) > ttlMillis;
    }

    public String toString() {
        StringBuffer sb = new StringBuffer();
        sb.append("SessionHandle{");
        sb.append("handle='").append(handle).append('\'');
        sb.append(", issuedAtMillis=").append(issuedAtMillis);
        sb.append(", ttlMillis=").append(ttlMillis);
        sb.append('}');
        return sb.toString();
    }
}
