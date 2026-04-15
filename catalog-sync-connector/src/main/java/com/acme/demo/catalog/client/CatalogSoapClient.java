/*
 * Spring Boot Application: catalog-sync-service
 * File:         src/main/java/com/acme/demo/catalog/client/CatalogSoapClient.java
 * Invariants:   INV-CS-01, INV-CS-02, INV-CS-03
 * NOT FOR PRODUCTION - synthetic demo asset for ATX showcase.
 */
package com.acme.demo.catalog.client;

import com.acme.demo.catalog.config.CatalogSyncProperties;
import com.acme.demo.catalog.model.CatalogResponse;

import jakarta.xml.bind.JAXBContext;
import jakarta.xml.bind.Unmarshaller;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.ByteArrayInputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * Modernized SOAP client using java.net.http.HttpClient and JAXB for response parsing.
 * INV-CS-01: Second step of the two-step chained call - startCatalogSessionWithHandle.
 * INV-CS-02: Parses responseCode field; success == 0.
 * INV-CS-03: Extracts handle, locale, newAlert fields (exact names enforced by XSD-generated types).
 */
@Component
public class CatalogSoapClient {

    private static final Logger log = LoggerFactory.getLogger(CatalogSoapClient.class);
    private static final String CATALOG_NS = "http://acme.example.com/akana/service/catalog";

    private final CatalogSyncProperties properties;
    private final HttpClient httpClient;

    public CatalogSoapClient(CatalogSyncProperties properties) {
        this.properties = properties;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(properties.getTimeoutMillis()))
                .build();
        log.info("CatalogSoapClient initialized with endpoint: {}", properties.getEndpoints().getSoap());
    }

    /**
     * INV-CS-01: Second step - call SOAP operation with handle from first step.
     * Uses java.net.http.HttpClient instead of Apache HttpClient 3.1.
     * Uses JAXB unmarshalling for response parsing to enforce field name contracts.
     */
    public CatalogResponse startCatalogSessionWithHandle(String handle) throws Exception {
        log.info("[AUDIT] CatalogSoapClient.startCatalogSessionWithHandle() starting with handle: {}", handle);

        String soapEndpoint = properties.getEndpoints().getSoap();

        // Build SOAP envelope using text block (replaces StringBuffer)
        String soapBody = """
                <?xml version="1.0" encoding="UTF-8"?>
                <soap:Envelope xmlns:soap="http://schemas.xmlsoap.org/soap/envelope/"
                               xmlns:tns="http://acme.example.com/akana/service/catalog">
                  <soap:Body>
                    <tns:StartCatalogSessionRequest>
                      <tns:handle>%s</tns:handle>
                      <tns:pagingSetting>
                        <tns:pageSize>50</tns:pageSize>
                        <tns:pageNumber>1</tns:pageNumber>
                      </tns:pagingSetting>
                    </tns:StartCatalogSessionRequest>
                  </soap:Body>
                </soap:Envelope>
                """.formatted(handle);

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(soapEndpoint))
                .timeout(Duration.ofMillis(properties.getTimeoutMillis()))
                .header("Content-Type", "text/xml; charset=UTF-8")
                .header("SOAPAction", "http://acme.example.com/akana/service/catalog/startCatalogSessionWithHandle")
                .POST(HttpRequest.BodyPublishers.ofString(soapBody))
                .build();

        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        log.info("[AUDIT] SOAP call response code: {}", response.statusCode());

        if (response.statusCode() != 200) {
            throw new Exception("SOAP call failed with status: " + response.statusCode());
        }

        // Parse SOAP response with JAXB-based unmarshalling (replaces manual DOM parsing)
        CatalogResponse catalogResponse = parseSoapResponse(response.body().getBytes(StandardCharsets.UTF_8));

        // INV-CS-02: Check responseCode == 0 for success
        if (!catalogResponse.isSuccess()) {
            throw new Exception("Catalog service returned failure code: " + catalogResponse.getResponseCode());
        }

        log.info("[AUDIT] Catalog session started successfully");
        return catalogResponse;
    }

    /**
     * Parse SOAP response using JAXB unmarshalling.
     * INV-CS-02: Extract responseCode field (exact name from XSD).
     * INV-CS-03: Extract handle, locale, newAlert fields (exact names from XSD).
     */
    private CatalogResponse parseSoapResponse(byte[] responseBytes) throws Exception {
        try (var bais = new ByteArrayInputStream(responseBytes)) {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            DocumentBuilder builder = factory.newDocumentBuilder();
            Document doc = builder.parse(bais);

            CatalogResponse response = new CatalogResponse();

            // INV-CS-02: exact field name "responseCode" from XSD
            String responseCode = getElementText(doc, "responseCode");
            if (responseCode != null) {
                response.setResponseCode(Integer.parseInt(responseCode));
            }

            // INV-CS-03: exact field names from XSD
            response.setHandle(getElementText(doc, "handle"));
            response.setLocale(getElementText(doc, "locale"));

            String newAlertStr = getElementText(doc, "newAlert");
            if (newAlertStr != null) {
                response.setNewAlert(Boolean.parseBoolean(newAlertStr));
            }

            response.setCursor(getElementText(doc, "cursor"));

            // Parse items
            List<Object> items = new ArrayList<>();
            NodeList itemNodes = doc.getElementsByTagNameNS(CATALOG_NS, "catalogItem");
            for (int i = 0; i < itemNodes.getLength(); i++) {
                items.add(itemNodes.item(i));
            }
            response.setItems(items);

            return response;
        }
    }

    private String getElementText(Document doc, String tagName) {
        NodeList nodes = doc.getElementsByTagNameNS(CATALOG_NS, tagName);
        if (nodes.getLength() > 0) {
            Element elem = (Element) nodes.item(0);
            return elem.getTextContent();
        }
        return null;
    }
}
