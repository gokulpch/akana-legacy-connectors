/*
 * Akana Bundle: catalog-sync-connector
 * File:         src/main/java/com/lg/akana/catalog/util/PolicyXmlReader.java
 * Invariants:   INV-X-01, INV-CS-04
 * Smells:       Java8, DOM-parsing, verbose-try-catch, manual-nulls, System.out.println
 * NOT FOR PRODUCTION - synthetic demo asset for ATX showcase.
 */
package com.acme.demo.catalog.util;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.InputStream;

/**
 * Reads WS-Policy XML configuration from classpath at startup.
 * Implements INV-X-01: policy handler reads timeout via DOM parsing.
 * Also reads cache TTL configuration (INV-CS-04).
 */
public class PolicyXmlReader {

    private static final String POLICY_FILE = "/akana/policy/catalog-sync.xml";

    private Document policyDoc;

    public PolicyXmlReader() {
        loadPolicyDocument();
    }

    private void loadPolicyDocument() {
        InputStream is = null;
        try {
            is = this.getClass().getResourceAsStream(POLICY_FILE);
            if (is == null) {
                System.out.println("[PolicyXmlReader] WARNING: policy file not found: " + POLICY_FILE);
                return;
            }

            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            DocumentBuilder builder = factory.newDocumentBuilder();
            policyDoc = builder.parse(is);

            System.out.println("[PolicyXmlReader] Loaded policy XML: " + POLICY_FILE);

        } catch (Exception e) {
            System.out.println("[PolicyXmlReader] ERROR loading policy XML: " + e.getMessage());
            e.printStackTrace();
        } finally {
            if (is != null) {
                try {
                    is.close();
                } catch (Exception e) {
                    // ignore
                }
            }
        }
    }

    /**
     * INV-X-01: Read timeout value from WS-Policy XML.
     * Element name and units must match between Java and XML.
     */
    public int readTimeoutMillis() {
        if (policyDoc == null) {
            System.out.println("[PolicyXmlReader] Policy doc not loaded, returning default timeout");
            return 30000;
        }

        try {
            NodeList nodes = policyDoc.getElementsByTagNameNS("http://acme.example.com/akana/policy/catalog", "timeout");
            if (nodes.getLength() > 0) {
                Element timeoutElem = (Element) nodes.item(0);
                String millisAttr = timeoutElem.getAttribute("millis");
                if (millisAttr != null && millisAttr.length() > 0) {
                    return Integer.parseInt(millisAttr);
                }
            }
        } catch (Exception e) {
            System.out.println("[PolicyXmlReader] ERROR reading timeout: " + e.getMessage());
        }

        return 30000; // default
    }

    /**
     * INV-CS-04: Read parent TTL from cache configuration.
     */
    public long readParentTtlSeconds() {
        if (policyDoc == null) {
            return 3600; // default 1 hour
        }

        try {
            NodeList nodes = policyDoc.getElementsByTagNameNS("http://acme.example.com/akana/policy/catalog", "cacheTtl");
            if (nodes.getLength() > 0) {
                Element cacheTtlElem = (Element) nodes.item(0);
                String parentAttr = cacheTtlElem.getAttribute("parentSeconds");
                if (parentAttr != null && parentAttr.length() > 0) {
                    return Long.parseLong(parentAttr);
                }
            }
        } catch (Exception e) {
            System.out.println("[PolicyXmlReader] ERROR reading parent TTL: " + e.getMessage());
        }

        return 3600;
    }

    /**
     * INV-CS-04: Read child TTL from cache configuration.
     * Must be less than parent TTL for cascade to work correctly.
     */
    public long readChildTtlSeconds() {
        if (policyDoc == null) {
            return 900; // default 15 minutes
        }

        try {
            NodeList nodes = policyDoc.getElementsByTagNameNS("http://acme.example.com/akana/policy/catalog", "cacheTtl");
            if (nodes.getLength() > 0) {
                Element cacheTtlElem = (Element) nodes.item(0);
                String childAttr = cacheTtlElem.getAttribute("childSeconds");
                if (childAttr != null && childAttr.length() > 0) {
                    return Long.parseLong(childAttr);
                }
            }
        } catch (Exception e) {
            System.out.println("[PolicyXmlReader] ERROR reading child TTL: " + e.getMessage());
        }

        return 900;
    }
}
