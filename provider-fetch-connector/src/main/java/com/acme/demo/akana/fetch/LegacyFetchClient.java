/*
 * Akana Bundle: provider-fetch-connector
 * File:         src/main/java/com/lg/akana/fetch/LegacyFetchClient.java
 * Invariants:   INV-PF-01, INV-PF-04
 * Smells:       Java8, httpclient-3.1, verbose-try-catch-finally, manual-close, System.out.println, StringBuffer
 * NOT FOR PRODUCTION - synthetic demo asset for ATX showcase.
 */
package com.acme.demo.fetch;

import com.acme.demo.fetch.model.FetchRequest;
import com.acme.demo.fetch.model.FetchResponse;
import org.apache.commons.httpclient.HttpClient;
import org.apache.commons.httpclient.methods.PostMethod;
import org.apache.commons.httpclient.methods.PutMethod;
import org.apache.commons.httpclient.methods.StringRequestEntity;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.HashMap;
import java.util.Map;
import java.util.Properties;

/**
 * Legacy HTTP client for provider data fetch.
 * INV-PF-01: Implements TWO methods for the same logical operation (PUT and POST).
 * INV-PF-04: Returns raw ISO-8601 expiresIn string without parsing.
 */
public class LegacyFetchClient {

    private String fetchEndpoint;

    public LegacyFetchClient() {
        loadConfiguration();
    }

    private void loadConfiguration() {
        InputStream is = null;
        try {
            is = this.getClass().getResourceAsStream("/config.properties");
            if (is == null) {
                System.out.println("[LegacyFetchClient] WARN: config.properties not found, using defaults");
                this.fetchEndpoint = "http://provider.example.acme/data/v1/fetch";
                return;
            }

            Properties props = new Properties();
            props.load(is);

            this.fetchEndpoint = props.getProperty("fetch.provider.endpoint");
            System.out.println("[LegacyFetchClient] Loaded endpoint: " + fetchEndpoint);

        } catch (IOException e) {
            System.out.println("[LegacyFetchClient] ERROR loading config: " + e.getMessage());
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
     * INV-PF-01: Shape A - Fetch via PUT with query parameters.
     */
    public FetchResponse fetchViaPut(FetchRequest request) throws Exception {
        System.out.println("[AUDIT] LegacyFetchClient.fetchViaPut() starting: " + request);

        HttpClient httpClient = new HttpClient();
        PutMethod put = null;
        InputStream responseStream = null;

        try {
            // Build URL with query parameters (legacy string concatenation)
            StringBuffer urlBuilder = new StringBuffer(fetchEndpoint);
            urlBuilder.append("?account=").append(request.getAccount());
            urlBuilder.append("&region=").append(request.getRegion());
            urlBuilder.append("&brandID=").append(request.getBrandID());

            put = new PutMethod(urlBuilder.toString());
            put.setRequestHeader("Accept", "application/json");

            int statusCode = httpClient.executeMethod(put);
            System.out.println("[AUDIT] PUT response code: " + statusCode);

            if (statusCode != 200) {
                throw new Exception("Fetch failed with status: " + statusCode);
            }

            responseStream = put.getResponseBodyAsStream();
            return parseResponse(responseStream);

        } catch (Exception e) {
            System.out.println("[AUDIT] ERROR in fetchViaPut: " + e.getMessage());
            throw e;
        } finally {
            if (responseStream != null) {
                try {
                    responseStream.close();
                } catch (IOException e) {
                    // ignore
                }
            }
            if (put != null) {
                put.releaseConnection();
            }
        }
    }

    /**
     * INV-PF-01: Shape B - Fetch via POST with JSON body.
     */
    public FetchResponse fetchViaPost(FetchRequest request) throws Exception {
        System.out.println("[AUDIT] LegacyFetchClient.fetchViaPost() starting: " + request);

        HttpClient httpClient = new HttpClient();
        PostMethod post = null;
        InputStream responseStream = null;

        try {
            post = new PostMethod(fetchEndpoint);

            // Build JSON body via string concatenation (legacy smell)
            StringBuffer jsonBody = new StringBuffer();
            jsonBody.append("{");
            jsonBody.append("\"account\":\"").append(request.getAccount()).append("\",");
            jsonBody.append("\"region\":\"").append(request.getRegion()).append("\",");
            jsonBody.append("\"brandID\":\"").append(request.getBrandID()).append("\"");
            jsonBody.append("}");

            StringRequestEntity requestEntity = new StringRequestEntity(
                jsonBody.toString(),
                "application/json",
                "UTF-8"
            );
            post.setRequestEntity(requestEntity);

            int statusCode = httpClient.executeMethod(post);
            System.out.println("[AUDIT] POST response code: " + statusCode);

            if (statusCode != 200) {
                throw new Exception("Fetch failed with status: " + statusCode);
            }

            responseStream = post.getResponseBodyAsStream();
            return parseResponse(responseStream);

        } catch (Exception e) {
            System.out.println("[AUDIT] ERROR in fetchViaPost: " + e.getMessage());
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

    /**
     * Parse JSON response (crude indexOf-based parsing - legacy smell).
     * INV-PF-04: Extract expiresIn as raw ISO-8601 string.
     */
    private FetchResponse parseResponse(InputStream responseStream) throws IOException {
        BufferedReader reader = new BufferedReader(new InputStreamReader(responseStream, "UTF-8"));

        String line;
        String cacheKey = null;
        String expiresIn = null;
        Map payload = new HashMap(); // raw type

        while ((line = reader.readLine()) != null) {
            // Extremely crude JSON parsing (legacy smell)
            if (line.indexOf("\"cacheKey\"") >= 0) {
                int start = line.indexOf(":") + 1;
                int end = line.lastIndexOf("\"");
                if (start > 0 && end > start) {
                    cacheKey = line.substring(start, end).trim().replace("\"", "");
                }
            }
            // INV-PF-04: Extract raw ISO-8601 timestamp string
            if (line.indexOf("\"expiresIn\"") >= 0) {
                int start = line.indexOf(":") + 1;
                int end = line.length();
                if (line.indexOf(",") > 0) {
                    end = line.indexOf(",");
                }
                expiresIn = line.substring(start, end).trim().replace("\"", "");
            }
            // Just store one dummy payload entry
            if (line.indexOf("\"data\"") >= 0) {
                payload.put("data", "mock-payload");
            }
        }

        FetchResponse response = new FetchResponse(payload, cacheKey, expiresIn);
        System.out.println("[AUDIT] Parsed response: " + response);

        return response;
    }
}
