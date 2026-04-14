/*
 * Akana Bundle: catalog-sync-connector
 * File:         src/main/java/com/lg/akana/catalog/client/SessionHandleClient.java
 * Invariants:   INV-CS-01
 * Smells:       Java8, httpclient-3.1, verbose-try-catch-finally, manual-close, System.out.println, hardcoded-endpoints
 * NOT FOR PRODUCTION - synthetic demo asset for ATX showcase.
 */
package com.acme.demo.catalog.client;

import com.acme.demo.catalog.model.SessionHandle;
import org.apache.commons.httpclient.HttpClient;
import org.apache.commons.httpclient.methods.PostMethod;
import org.apache.commons.httpclient.methods.StringRequestEntity;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.Properties;

/**
 * REST client for fetching session handles.
 * INV-CS-01: First step of the two-step chained call.
 * Uses Apache HttpClient 3.1 (legacy).
 */
public class SessionHandleClient {

    private String handleEndpoint;
    private String clientId;
    private String grantType;

    public SessionHandleClient() {
        loadConfiguration();
    }

    private void loadConfiguration() {
        InputStream is = null;
        try {
            is = this.getClass().getResourceAsStream("/config.properties");
            if (is == null) {
                System.out.println("[SessionHandleClient] WARN: config.properties not found, using defaults");
                this.handleEndpoint = "http://provider.example.acme/catalog/realms/CATALOGJ/protocol/session-handle/issue";
                this.clientId = "catalogsync";
                this.grantType = "session";
                return;
            }

            Properties props = new Properties();
            props.load(is);

            this.handleEndpoint = props.getProperty("catalog.handle.endpoint");
            this.clientId = props.getProperty("catalog.client.id", "catalogsync");
            this.grantType = props.getProperty("catalog.grant.type", "session");

            System.out.println("[SessionHandleClient] Loaded endpoint: " + handleEndpoint);

        } catch (IOException e) {
            System.out.println("[SessionHandleClient] ERROR loading config: " + e.getMessage());
            e.printStackTrace();
        } finally {
            if (is != null) {
                try {
                    is.close();
                } catch (IOException e) {
                    // ignore
                }
            }
        }
    }

    /**
     * INV-CS-01: Fetch session handle from REST endpoint (first step).
     */
    public SessionHandle fetchHandle() throws Exception {
        System.out.println("[AUDIT] SessionHandleClient.fetchHandle() starting...");

        HttpClient httpClient = new HttpClient();
        PostMethod post = null;
        InputStream responseStream = null;

        try {
            post = new PostMethod(handleEndpoint);

            // Hardcoded request body via String concatenation (legacy smell)
            StringBuffer body = new StringBuffer();
            body.append("grant_type=").append(grantType);
            body.append("&client_id=").append(clientId);

            StringRequestEntity requestEntity = new StringRequestEntity(
                body.toString(),
                "application/x-www-form-urlencoded",
                "UTF-8"
            );
            post.setRequestEntity(requestEntity);

            int statusCode = httpClient.executeMethod(post);
            System.out.println("[AUDIT] Handle fetch response code: " + statusCode);

            if (statusCode != 200) {
                throw new Exception("Handle fetch failed with status: " + statusCode);
            }

            responseStream = post.getResponseBodyAsStream();
            BufferedReader reader = new BufferedReader(new InputStreamReader(responseStream, "UTF-8"));

            // Parse response (mock JSON parsing via simple string ops)
            String line;
            String handle = null;
            int expiresIn = 3600;

            while ((line = reader.readLine()) != null) {
                // Extremely crude JSON parsing (legacy smell)
                if (line.indexOf("\"handle\"") >= 0) {
                    int start = line.indexOf(":") + 1;
                    int end = line.lastIndexOf("\"");
                    if (start > 0 && end > start) {
                        handle = line.substring(start, end).trim();
                        handle = handle.replace("\"", "");
                    }
                }
                if (line.indexOf("\"expires_in\"") >= 0) {
                    int start = line.indexOf(":") + 1;
                    int end = line.length();
                    if (line.indexOf(",") > 0) {
                        end = line.indexOf(",");
                    }
                    String expStr = line.substring(start, end).trim();
                    expiresIn = Integer.parseInt(expStr);
                }
            }

            if (handle == null) {
                throw new Exception("No handle returned from endpoint");
            }

            long issuedAt = System.currentTimeMillis();
            long ttlMillis = expiresIn * 1000L;

            SessionHandle sessionHandle = new SessionHandle(handle, issuedAt, ttlMillis);
            System.out.println("[AUDIT] Session handle fetched: " + handle);

            return sessionHandle;

        } catch (Exception e) {
            System.out.println("[AUDIT] ERROR in fetchHandle: " + e.getMessage());
            throw e;
        } finally {
            if (responseStream != null) {
                try {
                    responseStream.close();
                } catch (IOException e) {
                    // ignore
                }
            }
            if (post != null) {
                post.releaseConnection();
            }
        }
    }
}
