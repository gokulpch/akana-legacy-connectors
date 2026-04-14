/*
 * Akana Bundle: catalog-sync-connector
 * File:         src/main/java/com/lg/akana/catalog/model/CatalogCursor.java
 * Invariants:   INV-CS-04
 * Smells:       Java8, raw-types, verbose-getters-setters, manual-nulls
 * NOT FOR PRODUCTION - synthetic demo asset for ATX showcase.
 */
package com.acme.demo.catalog.model;

/**
 * Represents a paged catalog cursor derived from a parent session handle.
 * Subject to child TTL (INV-CS-04). When the parent handle expires or is
 * evicted, all child cursors must be invalidated immediately.
 */
public class CatalogCursor {

    private String cursorId;
    private String parentHandle;
    private long issuedAtMillis;
    private long ttlMillis;
    private int pageOffset;

    public CatalogCursor() {
    }

    public CatalogCursor(String cursorId, String parentHandle, long issuedAtMillis, long ttlMillis, int pageOffset) {
        this.cursorId = cursorId;
        this.parentHandle = parentHandle;
        this.issuedAtMillis = issuedAtMillis;
        this.ttlMillis = ttlMillis;
        this.pageOffset = pageOffset;
    }

    public String getCursorId() {
        return cursorId;
    }

    public void setCursorId(String cursorId) {
        this.cursorId = cursorId;
    }

    public String getParentHandle() {
        return parentHandle;
    }

    public void setParentHandle(String parentHandle) {
        this.parentHandle = parentHandle;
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

    public int getPageOffset() {
        return pageOffset;
    }

    public void setPageOffset(int pageOffset) {
        this.pageOffset = pageOffset;
    }

    public boolean isExpired() {
        long now = System.currentTimeMillis();
        return (now - issuedAtMillis) > ttlMillis;
    }

    public String toString() {
        StringBuffer sb = new StringBuffer();
        sb.append("CatalogCursor{");
        sb.append("cursorId='").append(cursorId).append('\'');
        sb.append(", parentHandle='").append(parentHandle).append('\'');
        sb.append(", issuedAtMillis=").append(issuedAtMillis);
        sb.append(", ttlMillis=").append(ttlMillis);
        sb.append(", pageOffset=").append(pageOffset);
        sb.append('}');
        return sb.toString();
    }
}
