/*
 * Spring Boot Application: catalog-sync-service
 * File:         src/main/java/com/acme/demo/catalog/CatalogSyncApplication.java
 * Replaces:     BundleActivator.java (OSGi lifecycle)
 * NOT FOR PRODUCTION - synthetic demo asset for ATX showcase.
 */
package com.acme.demo.catalog;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

import com.acme.demo.catalog.config.CatalogSyncProperties;

/**
 * Spring Boot entry point for the Catalog Sync service.
 * Replaces OSGi BundleActivator lifecycle with Spring Boot lifecycle.
 */
@SpringBootApplication
@EnableConfigurationProperties(CatalogSyncProperties.class)
public class CatalogSyncApplication {

    private static final Logger log = LoggerFactory.getLogger(CatalogSyncApplication.class);

    public static void main(String[] args) {
        SpringApplication.run(CatalogSyncApplication.class, args);
    }

    /**
     * Replaces BundleActivator.start() and CatalogSyncPolicyHandler.init() initialization.
     */
    @PostConstruct
    public void onStartup() {
        log.info("======================================================");
        log.info("  Catalog Sync Service STARTING");
        log.info("======================================================");
        log.info("Catalog Sync Service started successfully");
    }

    /**
     * Replaces BundleActivator.stop() and CatalogSyncPolicyHandler.destroy() cleanup.
     */
    @PreDestroy
    public void onShutdown() {
        log.info("Catalog Sync Service STOPPING...");
        log.info("Catalog Sync Service stopped");
    }
}
