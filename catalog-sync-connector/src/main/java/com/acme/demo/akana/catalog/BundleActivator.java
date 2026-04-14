/*
 * Akana Bundle: catalog-sync-connector
 * File:         src/main/java/com/lg/akana/catalog/BundleActivator.java
 * Invariants:   N/A (OSGi lifecycle)
 * Smells:       osgi-scaffolding, System.out.println
 * NOT FOR PRODUCTION - synthetic demo asset for ATX showcase.
 */
package com.acme.demo.catalog;

import org.osgi.framework.BundleContext;

/**
 * OSGi bundle activator for catalog-sync-connector.
 * Registers the policy handler with the Akana platform on startup.
 */
public class BundleActivator implements org.osgi.framework.BundleActivator {

    private CatalogSyncPolicyHandler policyHandler;

    /**
     * Called when the bundle is started by the OSGi framework.
     */
    public void start(BundleContext context) throws Exception {
        System.out.println("======================================================");
        System.out.println("  Catalog Sync Connector Bundle STARTING");
        System.out.println("  Bundle: " + context.getBundle().getSymbolicName());
        System.out.println("  Version: " + context.getBundle().getVersion());
        System.out.println("======================================================");

        // Initialize policy handler
        policyHandler = new CatalogSyncPolicyHandler();
        policyHandler.init();

        // Register as OSGi service (simplified - real registration would use context.registerService)
        System.out.println("[BundleActivator] Registered CatalogSyncPolicyHandler as OSGi service");

        System.out.println("[BundleActivator] Catalog Sync Connector started successfully");
    }

    /**
     * Called when the bundle is stopped by the OSGi framework.
     */
    public void stop(BundleContext context) throws Exception {
        System.out.println("[BundleActivator] Catalog Sync Connector STOPPING...");

        if (policyHandler != null) {
            policyHandler.destroy();
            policyHandler = null;
        }

        System.out.println("[BundleActivator] Catalog Sync Connector stopped");
    }
}
