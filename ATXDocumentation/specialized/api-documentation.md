# API Documentation — Request/Response Examples

> **Back to**: [README](../README.md) · **Related**: [API Reference](../reference/api-reference.md) · [Data Models](../reference/data-models.md)

---

## catalog-sync-connector

### REST: Session Handle Request (Step 1)

**Request:**
```http
POST /catalog/realms/CATALOGJ/protocol/session-handle/issue HTTP/1.1
Host: provider.example.acme
Content-Type: application/x-www-form-urlencoded

grant_type=session&client_id=catalogsync
```

**Response (Success):**
```http
HTTP/1.1 200 OK
Content-Type: application/json

{
  "handle": "eyJhbGciOiJSUzI1NiIsInR5cCI6IkpXVCJ9...",
  "expires_in": 3600
}
```

### SOAP: StartCatalogSession Request (Step 2)

**Request:**
```http
POST /catalog/soap HTTP/1.1
Host: provider.example.acme
Content-Type: text/xml; charset=UTF-8
SOAPAction: http://acme.example.com/akana/service/catalog/startCatalogSessionWithHandle

<?xml version="1.0" encoding="UTF-8"?>
<soap:Envelope xmlns:soap="http://schemas.xmlsoap.org/soap/envelope/"
               xmlns:tns="http://acme.example.com/akana/service/catalog">
  <soap:Body>
    <tns:StartCatalogSessionRequest>
      <tns:handle>eyJhbGciOiJSUzI1NiIsInR5cCI6IkpXVCJ9...</tns:handle>
      <tns:pagingSetting>
        <tns:pageSize>50</tns:pageSize>
        <tns:pageNumber>1</tns:pageNumber>
      </tns:pagingSetting>
    </tns:StartCatalogSessionRequest>
  </soap:Body>
</soap:Envelope>
```

**Response (Success — responseCode == 0):**
```http
HTTP/1.1 200 OK
Content-Type: text/xml; charset=UTF-8

<?xml version="1.0" encoding="UTF-8"?>
<soap:Envelope xmlns:soap="http://schemas.xmlsoap.org/soap/envelope/"
               xmlns:tns="http://acme.example.com/akana/service/catalog">
  <soap:Body>
    <tns:StartCatalogSessionResponse>
      <tns:responseCode>0</tns:responseCode>
      <tns:locale>en_US</tns:locale>
      <tns:newAlert>false</tns:newAlert>
      <tns:handle>session-handle-abc123</tns:handle>
      <tns:cursor>cursor-page-1-xyz</tns:cursor>
      <tns:items>
        <tns:catalogItem>
          <tns:id>ITEM-001</tns:id>
          <tns:name>Widget Alpha</tns:name>
          <tns:price>29.99</tns:price>
          <tns:category>Electronics</tns:category>
        </tns:catalogItem>
        <tns:catalogItem>
          <tns:id>ITEM-002</tns:id>
          <tns:name>Gadget Beta</tns:name>
          <tns:price>49.99</tns:price>
          <tns:category>Accessories</tns:category>
        </tns:catalogItem>
      </tns:items>
    </tns:StartCatalogSessionResponse>
  </soap:Body>
</soap:Envelope>
```

**Response (Failure — responseCode != 0):**
```xml
<tns:StartCatalogSessionResponse>
  <tns:responseCode>5</tns:responseCode>
  <!-- Other fields may or may not be present -->
</tns:StartCatalogSessionResponse>
```

---

## provider-fetch-connector

### Shape A: Fetch via PUT (Query Parameters)

**Request:**
```http
PUT /v1/data/fetch?account=ACCT001&region=US-EAST&brandID=BRAND-X HTTP/1.1
Host: provider.example.acme
Accept: application/json
```

### Shape B: Fetch via POST (JSON Body)

**Request:**
```http
POST /v1/data/fetch HTTP/1.1
Host: provider.example.acme
Content-Type: application/json

{
  "account": "ACCT001",
  "region": "US-EAST",
  "brandID": "BRAND-X"
}
```

### Response (both shapes — identical format)

```http
HTTP/1.1 200 OK
Content-Type: application/json

{
  "cacheKey": "provider-cache-key-abc123",
  "expiresIn": "2026-04-20T13:13:15.686Z",
  "data": {
    "status": "active",
    "items": [
      {"id": "D-001", "value": "sample-data"}
    ]
  }
}
```

---

## XSD Schema Reference (catalog-sync)

### SessionHandleRequest
```xml
<xs:element name="SessionHandleRequest">
  <xs:complexType>
    <xs:sequence>
      <xs:element name="clientId" type="xs:string"/>
      <xs:element name="grantType" type="xs:string"/>
    </xs:sequence>
  </xs:complexType>
</xs:element>
```

### StartCatalogSessionRequest
```xml
<xs:element name="StartCatalogSessionRequest">
  <xs:complexType>
    <xs:sequence>
      <xs:element name="handle" type="xs:string"/>
      <xs:element name="pagingSetting" type="tns:PagingSetting"/>
    </xs:sequence>
  </xs:complexType>
</xs:element>
```

### CatalogItem
```xml
<xs:complexType name="CatalogItem">
  <xs:sequence>
    <xs:element name="id" type="xs:string"/>
    <xs:element name="name" type="xs:string"/>
    <xs:element name="price" type="xs:decimal"/>
    <xs:element name="category" type="xs:string" minOccurs="0"/>
  </xs:sequence>
</xs:complexType>
```
