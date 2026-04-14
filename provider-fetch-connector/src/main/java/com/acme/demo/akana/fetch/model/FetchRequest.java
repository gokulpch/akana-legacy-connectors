/*
 * Akana Bundle: provider-fetch-connector
 * File:         src/main/java/com/lg/akana/fetch/model/FetchRequest.java
 * Invariants:   INV-PF-01
 * Smells:       Java8, verbose-getters-setters, manual-nulls
 * NOT FOR PRODUCTION - synthetic demo asset for ATX showcase.
 */
package com.acme.demo.fetch.model;

/**
 * Request model for provider data fetch.
 * INV-PF-01: Same logical fields used in both PUT (query params) and POST (JSON body).
 */
public class FetchRequest {

    private String account;
    private String region;
    private String brandID;

    public FetchRequest() {
    }

    public FetchRequest(String account, String region, String brandID) {
        this.account = account;
        this.region = region;
        this.brandID = brandID;
    }

    public String getAccount() {
        return account;
    }

    public void setAccount(String account) {
        this.account = account;
    }

    public String getRegion() {
        return region;
    }

    public void setRegion(String region) {
        this.region = region;
    }

    public String getBrandID() {
        return brandID;
    }

    public void setBrandID(String brandID) {
        this.brandID = brandID;
    }

    public String toString() {
        StringBuffer sb = new StringBuffer();
        sb.append("FetchRequest{");
        sb.append("account='").append(account).append('\'');
        sb.append(", region='").append(region).append('\'');
        sb.append(", brandID='").append(brandID).append('\'');
        sb.append('}');
        return sb.toString();
    }
}
