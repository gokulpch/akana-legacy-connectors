/*
 * Akana Bundle: catalog-sync-connector
 * File:         src/main/java/com/lg/akana/catalog/model/CatalogResponse.java
 * Invariants:   INV-CS-02, INV-CS-03
 * Smells:       Java8, raw-types, verbose-getters-setters, manual-nulls
 * NOT FOR PRODUCTION - synthetic demo asset for ATX showcase.
 */
package com.acme.demo.catalog.model;

import java.util.List;

/**
 * Response envelope from catalog service operations.
 * INV-CS-02: responseCode field must be exactly "responseCode"; success == 0.
 * INV-CS-03: Must also carry "locale", "newAlert", "handle" fields (exact names).
 */
public class CatalogResponse {

    // INV-CS-02: exact field name
    private int responseCode;

    // INV-CS-03: exact field names
    private String handle;
    private String locale;
    private boolean newAlert;

    // Raw type on purpose - legacy smell
    private List items;
    private String cursor;

    public CatalogResponse() {
    }

    public int getResponseCode() {
        return responseCode;
    }

    public void setResponseCode(int responseCode) {
        this.responseCode = responseCode;
    }

    public String getHandle() {
        return handle;
    }

    public void setHandle(String handle) {
        this.handle = handle;
    }

    public String getLocale() {
        return locale;
    }

    public void setLocale(String locale) {
        this.locale = locale;
    }

    public boolean isNewAlert() {
        return newAlert;
    }

    public void setNewAlert(boolean newAlert) {
        this.newAlert = newAlert;
    }

    public List getItems() {
        return items;
    }

    public void setItems(List items) {
        this.items = items;
    }

    public String getCursor() {
        return cursor;
    }

    public void setCursor(String cursor) {
        this.cursor = cursor;
    }

    /**
     * INV-CS-02: Success when responseCode == 0
     */
    public boolean isSuccess() {
        return responseCode == 0;
    }

    public String toString() {
        StringBuffer sb = new StringBuffer();
        sb.append("CatalogResponse{");
        sb.append("responseCode=").append(responseCode);
        sb.append(", handle='").append(handle).append('\'');
        sb.append(", locale='").append(locale).append('\'');
        sb.append(", newAlert=").append(newAlert);
        sb.append(", cursor='").append(cursor).append('\'');
        sb.append(", items=").append(items != null ? items.size() : 0);
        sb.append('}');
        return sb.toString();
    }
}
