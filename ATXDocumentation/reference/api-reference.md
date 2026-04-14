# API Reference — External Protocol Contracts

> **Back to**: [README](../README.md) · **Related**: [Data Models](data-models.md) · [Interfaces](interfaces.md) · [Business Invariants](../specialized/business-invariants.md)

---

## catalog-sync-connector

### Inbound (from gateway)
- **Entry Point**: `CatalogSyncPolicyHandler.handleRequest(Object request, Object response)`
- **Parameters**: Both `Object` — opaque; in real Akana, these would be typed message contexts

### Outbound Step 1: Session Handle (REST)
- **Method**: `POST`
- **URL**: `http://provider.example.acme/catalog/realms/CATALOGJ/protocol/session-handle/issue`
- **Content-Type**: `application/x-www-form-urlencoded`
- **Request Body**: `grant_type=session&client_id=catalogsync`
- **Success Response** (HTTP 200, JSON):
  ```json
  {
    "handle": "<opaque-handle-string>",
    "expires_in": 3600
  }
  ```
- **Field names on the wire**: `handle` (String), `expires_in` (int, seconds)

### Outbound Step 2: Catalog Session (SOAP)
- **Method**: `POST`
- **URL**: `http://provider.example.acme/catalog/soap`
- **Content-Type**: `text/xml; charset=UTF-8`
- **SOAPAction**: `http://acme.example.com/akana/service/catalog/startCatalogSessionWithHandle`
- **Request Envelope**:
  ```xml
  <?xml version="1.0" encoding="UTF-8"?>
  <soap:Envelope xmlns:soap="http://schemas.xmlsoap.org/soap/envelope/"
                 xmlns:tns="http://acme.example.com/akana/service/catalog">
    <soap:Body>
      <tns:StartCatalogSessionRequest>
        <tns:handle>{handle from step 1}</tns:handle>
        <tns:pagingSetting>
          <tns:pageSize>50</tns:pageSize>
          <tns:pageNumber>1</tns:pageNumber>
        </tns:pagingSetting>
      </tns:StartCatalogSessionRequest>
    </soap:Body>
  </soap:Envelope>
  ```
- **Success Response** (HTTP 200, SOAP XML):
  ```xml
  <tns:StartCatalogSessionResponse>
    <tns:responseCode>0</tns:responseCode>
    <tns:locale>en_US</tns:locale>
    <tns:newAlert>false</tns:newAlert>
    <tns:handle>{session-handle}</tns:handle>
    <tns:cursor>{pagination-cursor}</tns:cursor>
    <tns:items>
      <tns:catalogItem>
        <tns:id>...</tns:id>
        <tns:name>...</tns:name>
        <tns:price>...</tns:price>
        <tns:category>...</tns:category>
      </tns:catalogItem>
    </tns:items>
  </tns:StartCatalogSessionResponse>
  ```
- **Success Condition**: `responseCode == 0` (INV-CS-02)
- **Required Fields**: `responseCode`, `handle`, `locale`, `newAlert` (INV-CS-03)
- **Namespace**: `http://acme.example.com/akana/service/catalog`
- **WSDL**: `catalog.wsdl` — defines `CatalogServicePortType` with `startCatalogSessionWithHandle` operation
- **XSD**: `catalog.xsd` — defines `StartCatalogSessionRequest`, `StartCatalogSessionResponse`, `PagingSetting`, `CatalogItem`, `CatalogItemList`

### Protocol Quirks (catalog-sync)
1. **Chained REST → SOAP**: Two different protocols for one logical operation (INV-CS-01)
2. **Custom success code**: `responseCode == 0` instead of HTTP status for business success (INV-CS-02)
3. **Exact XSD field names**: Java DOM parser uses namespace-aware lookup — field names must match XSD exactly (INV-CS-03)
4. **SOAP 1.1**: Uses `http://schemas.xmlsoap.org/soap/envelope/` (not SOAP 1.2)
5. **Hardcoded paging**: `pageSize=50`, `pageNumber=1` hardcoded in SOAP envelope

---

## provider-fetch-connector

### Inbound (from gateway)
- **Entry Point**: `FetchPolicyHandler.handleRequest(Object request, Object response)`
- **Parameters**: Both `Object` — opaque

### Outbound Shape A: Fetch via PUT
- **Method**: `PUT`
- **URL**: `http://provider.example.acme/data/v1/fetch?account={account}&region={region}&brandID={brandID}`
- **Accept**: `application/json`
- **Request Body**: None (query parameters only)
- **Query Parameters**: `account` (String, required), `region` (String, required), `brandID` (String, required)

### Outbound Shape B: Fetch via POST
- **Method**: `POST`
- **URL**: `http://provider.example.acme/data/v1/fetch`
- **Content-Type**: `application/json`
- **Request Body**:
  ```json
  {
    "account": "{account}",
    "region": "{region}",
    "brandID": "{brandID}"
  }
  ```

### Response (both shapes — identical)
- **HTTP 200, JSON**:
  ```json
  {
    "cacheKey": "<provider-cache-key>",
    "expiresIn": "2026-04-20T13:13:15.686Z",
    "data": { ... }
  }
  ```
- **Field names on the wire**: `cacheKey` (String), `expiresIn` (String — ISO-8601), `data` (Object)

### Protocol Quirks (provider-fetch)
1. **Dual request shapes**: PUT with query params (Shape A) vs POST with JSON body (Shape B) for the same operation (INV-PF-01)
2. **ISO-8601 Z-handling bug**: `expiresIn` uses trailing `Z` for UTC, but Java parser uses `SimpleDateFormat` which doesn't handle `Z` correctly (INV-PF-04)
3. **Per-IP rolling window**: Rate limit of 24 requests per IP per 24-hour rolling window (INV-PF-02/03) — NOT calendar day
4. **Field name casing**: `brandID` (capital ID) must match exactly in both PUT query param and POST JSON key
5. **Timestamp as string**: `expiresIn` is stored as raw ISO-8601 string, not parsed to numeric TTL

---

## REST Descriptor (provider-fetch, from `fetch-rest.xml`)

```xml
<rest-service>
  <service-name>ProviderFetchService</service-name>
  <resource path="/v1/data/fetch">
    <operation method="PUT">
      <parameter name="account" type="query" required="true"/>
      <parameter name="region" type="query" required="true"/>
      <parameter name="brandID" type="query" required="true"/>
      <response mediaType="application/json"/>
    </operation>
    <operation method="POST">
      <request mediaType="application/json"
               schema='{"account":"string","region":"string","brandID":"string"}'/>
      <response mediaType="application/json"/>
    </operation>
  </resource>
</rest-service>
```
