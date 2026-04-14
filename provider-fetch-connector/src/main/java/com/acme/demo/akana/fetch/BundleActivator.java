/*
 * Akana Bundle: provider-fetch-connector
 * File:         src/main/java/com/lg/akana/fetch/BundleActivator.java
 * Invariants:   N/A (OSGi lifecycle)
 * Smells:       osgi-scaffolding, System.out.println
 * NOT FOR PRODUCTION - synthetic demo asset for ATX showcase.
 */
package com.acme.demo.fetch;

import org.osgi.framework.BundleContext;

/**
 * OSGi bundle activator for provider-fetch-connector.
 * Registers the policy handler with the Akana platform on startup.
 */
public class BundleActivator implements org.osgi.framework.BundleActivator {

    private FetchPolicyHandler policyHandler;

    /**
     * Called when the bundle is started by the OSGi framework.
     */
    public void start(BundleContext context) throws Exception {
        System.out.println("======================================================");
        System.out.println("  Provider Fetch Connector Bundle STARTING");
        System.out.println("  Bundle: " + context.getBundle().getSymbolicName());
        System.out.println("  Version: " + context.getBundle().getVersion());
        System.out.println("======================================================");

        // Initialize policy handler
        policyHandler = new FetchPolicyHandler();
        policyHandler.init();

        // Register as OSGi service (simplified - real registration would use context.registerService)
        System.out.println("[BundleActivator] Registered FetchPolicyHandler as OSGi service");

        System.out.println("[BundleActivator] Provider Fetch Connector started successfully");
    }

    /**
     * Called when the bundle is stopped by the OSGi framework.
     */
    public void stop(BundleContext context) throws Exception {
        System.out.println("[BundleActivator] Provider Fetch Connector STOPPING...");

        if (policyHandler != null) {
            policyHandler.destroy();
            policyHandler = null;
        }

        System.out.println("[BundleActivator] Provider Fetch Connector stopped");
    }
}
