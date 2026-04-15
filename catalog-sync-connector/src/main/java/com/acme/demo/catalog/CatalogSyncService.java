/*
 * Spring Boot Application: catalog-sync-service
 * File:         src/main/java/com/acme/demo/catalog/CatalogSyncService.java
 * Replaces:     PolicyHandler.handleRequest(Object, Object)
 * NOT FOR PRODUCTION - synthetic demo asset for ATX showcase.
 */
package com.acme.demo.catalog;

import com.acme.demo.catalog.model.CatalogResponse;

/**
 * Domain-specific service interface for catalog synchronization.
 * Replaces the Akana PolicyHandler.handleRequest(Object, Object) contract
 * with a typed method signature.
 */
public interface CatalogSyncService {

    /**
     * Perform catalog synchronization using the two-step chained call pattern (INV-CS-01).
     *
     * @return the catalog response from the provider
     * @throws Exception if any step of the synchronization fails
     */
    CatalogResponse syncCatalog() throws Exception;
}
