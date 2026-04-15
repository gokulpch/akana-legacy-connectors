/*
 * Spring Boot Application: provider-fetch-service
 * File:         src/main/java/com/acme/demo/fetch/ProviderFetchService.java
 * NOT FOR PRODUCTION - synthetic demo asset for ATX showcase.
 */
package com.acme.demo.fetch;

import com.acme.demo.fetch.model.FetchRequest;
import com.acme.demo.fetch.model.FetchResponse;

/**
 * Domain-specific service interface for provider data fetch.
 * Replaces the Akana PolicyHandler.handleRequest(Object, Object) contract
 * with a typed method signature.
 */
public interface ProviderFetchService {

    /**
     * Fetch data from the provider with IP-bound quota enforcement.
     *
     * @param clientIp the client IP address for quota tracking (INV-PF-02)
     * @param request  the fetch request with account, region, brandID (INV-PF-01)
     * @return the fetch response from the provider
     * @throws Exception if quota exhausted or fetch fails
     */
    FetchResponse fetchData(String clientIp, FetchRequest request) throws Exception;
}
