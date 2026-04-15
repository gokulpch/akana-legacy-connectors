/*
 * Spring Boot Application: provider-fetch-service
 * File:         src/main/java/com/acme/demo/fetch/ProviderFetchApplication.java
 * Replaces:     BundleActivator.java (OSGi lifecycle)
 * NOT FOR PRODUCTION - synthetic demo asset for ATX showcase.
 */
package com.acme.demo.fetch;

import com.acme.demo.fetch.config.ProviderFetchProperties;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

/**
 * Spring Boot entry point for the Provider Fetch service.
 * Replaces OSGi BundleActivator lifecycle with Spring Boot lifecycle.
 */
@SpringBootApplication
@EnableConfigurationProperties(ProviderFetchProperties.class)
public class ProviderFetchApplication {

    private static final Logger log = LoggerFactory.getLogger(ProviderFetchApplication.class);

    public static void main(String[] args) {
        SpringApplication.run(ProviderFetchApplication.class, args);
    }

    /**
     * Replaces BundleActivator.start() and FetchPolicyHandler.init() initialization.
     */
    @PostConstruct
    public void onStartup() {
        log.info("======================================================");
        log.info("  Provider Fetch Service STARTING");
        log.info("======================================================");
        log.info("Provider Fetch Service started successfully");
    }

    /**
     * Replaces BundleActivator.stop() and FetchPolicyHandler.destroy() cleanup.
     */
    @PreDestroy
    public void onShutdown() {
        log.info("Provider Fetch Service STOPPING...");
        log.info("Provider Fetch Service stopped");
    }
}
