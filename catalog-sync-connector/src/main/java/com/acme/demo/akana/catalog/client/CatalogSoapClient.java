/*
 * Akana Bundle: catalog-sync-connector
 * File:         src/main/java/com/lg/akana/catalog/client/CatalogSoapClient.java
 * Invariants:   INV-CS-01, INV-CS-02, INV-CS-03
 * Smells:       Java8, httpclient-3.1, StringBuffer, DOM-parsing, verbose-try-catch-finally, manual-close, System.out.println
 * NOT FOR PRODUCTION - synthetic demo asset for ATX showcase.
 */
package com.acme.demo.catalog.client;

import com.acme.demo.catalog.model.CatalogResponse;
import org.apache.commons.httpclient.HttpClient;
import org.apache.commons.httpclient.methods.PostMethod;
import org.apache.commons.httpclient.methods.StringRequestEntity;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

/**
 * Hand-rolled SOAP client using javax.xml.ws + DOM.
 * INV-CS-01: Second step of the two-step chained call - startCatalogSessionWithHandle.
 * INV-CS-02: Parses responseCode field; success == 0.
 * INV-CS-03: Extracts handle, locale, newAlert fields (exact names).
 */
public class CatalogSoapClient {

    private String soapEndpoint;

    public CatalogSoapClient() {
        loadConfiguration();
    }

    private void loadConfiguration() {
        InputStream is = null;
        try {
            is = this.getClass().getResourceAsStream("/config.properties");
            if (is == null) {
                System.out.println("[CatalogSoapClient] WARN: config.properties not found, using defaults");
                this.soapEndpoint = "http://provider.example.acme/catalog/soap";
                return;
            }

            Properties props = new Properties();
            props.load(is);

            this.soapEndpoint = props.getProperty("catalog.soap.endpoint");
            System.out.println("[CatalogSoapClient] Loaded SOAP endpoint: " + soapEndpoint);

        } catch (IOException e) {
            System.out.println("[CatalogSoapClient] ERROR loading config: " + e.getMessage());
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
     * INV-CS-01: Second step - call SOAP operation with handle from first step.
     */
    public CatalogResponse startCatalogSessionWithHandle(String handle) throws Exception {
        System.out.println("[AUDIT] CatalogSoapClient.startCatalogSessionWithHandle() starting with handle: " + handle);

        HttpClient httpClient = new HttpClient();
        PostMethod post = null;
        InputStream responseStream = null;

        try {
            post = new PostMethod(soapEndpoint);

            // Build SOAP envelope using StringBuffer (legacy smell)
            StringBuffer soapBody = new StringBuffer();
            soapBody.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>");
            soapBody.append("<soap:Envelope xmlns:soap=\"http://schemas.xmlsoap.org/soap/envelope/\" ");
            soapBody.append("xmlns:tns=\"http://acme.example.com/akana/service/catalog\">");
            soapBody.append("<soap:Body>");
            soapBody.append("<tns:StartCatalogSessionRequest>");
            soapBody.append("<tns:handle>").append(handle).append("</tns:handle>");
            soapBody.append("<tns:pagingSetting>");
            soapBody.append("<tns:pageSize>50</tns:pageSize>");
            soapBody.append("<tns:pageNumber>1</tns:pageNumber>");
            soapBody.append("</tns:pagingSetting>");
            soapBody.append("</tns:StartCatalogSessionRequest>");
            soapBody.append("</soap:Body>");
            soapBody.append("</soap:Envelope>");

            StringRequestEntity requestEntity = new StringRequestEntity(
                soapBody.toString(),
                "text/xml; charset=UTF-8",
                "UTF-8"
            );
            post.setRequestEntity(requestEntity);
            post.setRequestHeader("SOAPAction", "http://acme.example.com/akana/service/catalog/startCatalogSessionWithHandle");

            int statusCode = httpClient.executeMethod(post);
            System.out.println("[AUDIT] SOAP call response code: " + statusCode);

            if (statusCode != 200) {
                throw new Exception("SOAP call failed with status: " + statusCode);
            }

            responseStream = post.getResponseBodyAsStream();
            byte[] responseBytes = readAllBytes(responseStream);

            // Parse SOAP response with DOM (legacy smell)
            CatalogResponse catalogResponse = parseSoapResponse(responseBytes);

            // INV-CS-02: Check responseCode == 0 for success
            if (!catalogResponse.isSuccess()) {
                throw new Exception("Catalog service returned failure code: " + catalogResponse.getResponseCode());
            }

            System.out.println("[AUDIT] Catalog session started successfully");
            return catalogResponse;

        } catch (Exception e) {
            System.out.println("[AUDIT] ERROR in startCatalogSessionWithHandle: " + e.getMessage());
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
     * Parse SOAP response using DOM.
     * INV-CS-02: Extract responseCode field (exact name).
     * INV-CS-03: Extract handle, locale, newAlert fields (exact names).
     */
    private CatalogResponse parseSoapResponse(byte[] responseBytes) throws Exception {
        ByteArrayInputStream bais = null;
        try {
            bais = new ByteArrayInputStream(responseBytes);

            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            DocumentBuilder builder = factory.newDocumentBuilder();
            Document doc = builder.parse(bais);

            CatalogResponse response = new CatalogResponse();

            // INV-CS-02: exact field name "responseCode"
            String responseCode = getElementText(doc, "responseCode");
            if (responseCode != null) {
                response.setResponseCode(Integer.parseInt(responseCode));
            }

            // INV-CS-03: exact field names
            response.setHandle(getElementText(doc, "handle"));
            response.setLocale(getElementText(doc, "locale"));

            String newAlertStr = getElementText(doc, "newAlert");
            if (newAlertStr != null) {
                response.setNewAlert(Boolean.parseBoolean(newAlertStr));
            }

            response.setCursor(getElementText(doc, "cursor"));

            // Parse items (simplified)
            List items = new ArrayList();
            NodeList itemNodes = doc.getElementsByTagNameNS("http://acme.example.com/akana/service/catalog", "catalogItem");
            for (int i = 0; i < itemNodes.getLength(); i++) {
                Element itemElem = (Element) itemNodes.item(i);
                // Just add element reference for now (raw type)
                items.add(itemElem);
            }
            response.setItems(items);

            return response;

        } finally {
            if (bais != null) {
                try {
                    bais.close();
                } catch (IOException e) {
                    // ignore
                }
            }
        }
    }

    private String getElementText(Document doc, String tagName) {
        NodeList nodes = doc.getElementsByTagNameNS("http://acme.example.com/akana/service/catalog", tagName);
        if (nodes.getLength() > 0) {
            Element elem = (Element) nodes.item(0);
            return elem.getTextContent();
        }
        return null;
    }

    private byte[] readAllBytes(InputStream is) throws IOException {
        byte[] buffer = new byte[8192];
        int bytesRead;
        ByteArrayInputStream dummy = null;

        // Crude implementation using ArrayList of bytes
        List byteList = new ArrayList();
        while ((bytesRead = is.read(buffer)) != -1) {
            for (int i = 0; i < bytesRead; i++) {
                byteList.add(new Byte(buffer[i]));
            }
        }

        byte[] result = new byte[byteList.size()];
        for (int i = 0; i < byteList.size(); i++) {
            result[i] = ((Byte) byteList.get(i)).byteValue();
        }
        return result;
    }
}
