# Artifact Map

This document maps every file in the repository to the invariants it implements and the cross-artifact relationships it participates in. Use this to trace how invariants span multiple artifact types.

---

## Artifact Role Classification

Before the per-file mapping, this section classifies every artifact by its role in the API architecture. This classification is critical — it shows why this transformation spans three distinct layers, not just Java code.

### Akana Platform Artifacts (Layer 1 — Removed During Migration)

These artifacts exist solely because the connectors run inside the Akana OSGi gateway. They are removed during migration to standalone services. Their responsibilities (lifecycle, config, registration) are replaced by Spring Boot equivalents.

| Artifact | Module | What It Does | Migration Action |
|----------|--------|-------------|-----------------|
| `BundleActivator.java` | Both | OSGi lifecycle — `start()`/`stop()` hooks | Removed. Replaced by Spring Boot `@PostConstruct`/`@PreDestroy`. |
| `PolicyHandler.java` | Both | Akana's abstract base class for connector handlers | Removed. Replaced by domain-specific service interface. |
| `bundle-descriptor.xml` | Both | OSGi service registration — binds implementation to PolicyHandler interface | Removed. Replaced by Spring `@Service` / `@Bean`. |
| `deployment.xml` | Both | Akana deployment metadata — policy attachment, auto-start | Removed. Replaced by Spring Boot application config. |
| `MANIFEST.MF` | Both | OSGi manifest — Import-Package, Export-Package, Bundle-Activator | Removed. Standard Maven dependency management. |
| `catalog-sync.xml` | Catalog | WS-Policy XML — timeout, TTL, fault mapping config | Removed. Values moved to `application.yml`. |
| `provider-fetch.xml` | Fetch | WS-Policy XML — timeout, rate limit, fault mapping | Removed. Values moved to `application.yml`. |
| `PolicyXmlReader.java` | Both | DOM parser that reads WS-Policy XML at startup | Removed. Replaced by Spring `@ConfigurationProperties`. |

### Provider API Contract Artifacts (Layer 2 — External API Coupling)

These artifacts define the contract with external provider APIs. They are NOT controlled by us — the provider defines the WSDL, XSD, field names, and API shapes. These contracts survive the transformation; only the implementation changes.

| Artifact | Module | What It Defines | Transformation Strategy |
|----------|--------|----------------|------------------------|
| `catalog.wsdl` | Catalog | SOAP service contract — `startCatalogSessionWithHandle` operation, binding, port | RETAINED as source for JAX-WS/CXF code generation. Hand-rolled StringBuffer SOAP builder is replaced by generated client. |
| `catalog.xsd` | Catalog | XML Schema — exact field names (`responseCode`, `handle`, `locale`, `newAlert`) and types | RETAINED as source for JAXB model generation. Hand-rolled DOM parsing is replaced by generated model classes. Field names are enforced at compile time. |
| `fetch-rest.xml` | Fetch | REST service descriptor — dual PUT/POST operations on `/v1/data/fetch` | REPLACED by OpenAPI 3.0 spec. Both operations must be preserved. The Akana-proprietary `<rest-service>` format becomes industry-standard OpenAPI. |
| `config.properties` | Both | Hardcoded provider endpoint URLs | REPLACED by `application.yml` with environment variable overrides. URLs become externalized config. |
| `CatalogResponse.java` | Catalog | Java model with provider-defined field names | Field names (`responseCode`, `handle`, `locale`, `newAlert`) are provider contract — they MUST match XSD. If using JAXB codegen, the generated model enforces this automatically. |
| `FetchResponse.java` | Fetch | Java model with raw ISO-8601 `expiresIn` field | `expiresIn` format is provider-defined. Parser modernization must be validated against provider's actual timestamp format. |
| `FetchRequest.java` | Fetch | Request model — same fields for both PUT and POST shapes | Fields `account`, `region`, `brandID` map to both query params (PUT) and JSON body (POST). Both shapes are provider-defined. |

### Java Implementation Artifacts (Layer 3 — Code-Level Patterns)

These are the Java classes that implement the integration logic. A Java upgrade tool can modernize syntax here, but CANNOT safely modernize behavior without understanding Layers 1 and 2.

| Artifact | Module | What It Implements | Why Java Tools Aren't Enough |
|----------|--------|-------------------|------------------------------|
| `CatalogSyncPolicyHandler.java` | Catalog | Orchestrates chained REST→SOAP call, manages cache, enforces fault mapping | Extends Akana `PolicyHandler` (Layer 1). Reads config from WS-Policy XML (Layer 1). Enforces field name contract from XSD (Layer 2). |
| `SessionHandleClient.java` | Catalog | REST client — step 1 of chained call | Uses Apache HttpClient 3.1 with timeout from WS-Policy XML (Layer 1). Endpoint from config.properties (Layer 2). |
| `CatalogSoapClient.java` | Catalog | SOAP client — step 2 of chained call | Builds SOAP envelope matching WSDL (Layer 2). Parses response matching XSD field names (Layer 2). |
| `HandleCursorCache.java` | Catalog | Synchronized HashMap cache with parent-child cascade | Cascade semantics are a session lifecycle contract (Layer 2). TTL values from WS-Policy XML (Layer 1). |
| `FetchPolicyHandler.java` | Fetch | Orchestrates dual shapes, enforces quota, handles response | Extends Akana `PolicyHandler` (Layer 1). Reads config from WS-Policy XML (Layer 1). Dual shapes from REST descriptor (Layer 2). |
| `LegacyFetchClient.java` | Fetch | HTTP client with dual PUT/POST shapes | Dual shapes correspond to `fetch-rest.xml` operations (Layer 2). Timeout from WS-Policy XML (Layer 1). |
| `IpBoundQuotaCache.java` | Fetch | IP-bound rolling window quota + Jedis reference | Rate limit value from WS-Policy XML (Layer 1). Rolling window is provider's rate limit terms (Layer 2). |
| `IsoExpiryParser.java` | Fetch | ISO-8601 timestamp parser with Z-handling bug | Bug is a provider timestamp format quirk (Layer 2). |
| `SessionHandle.java` | Catalog | Session handle model with TTL-based expiry | Parent in cache cascade (Layer 2 lifecycle contract). |
| `CatalogCursor.java` | Catalog | Paged cursor model — child of session handle | Child in cache cascade, tracks `parentHandle`. |

---

## Per-File Detail: Catalog Sync Connector

### Java Source Files

| File | Invariants | Role | Cross-Artifact Dependencies |
|------|-----------|------|----------------------------|
| `CatalogSyncPolicyHandler.java` | INV-X-01, INV-X-02, INV-CS-01, INV-CS-02, INV-CS-03, INV-CS-04, INV-CS-05 | Main orchestrator — chains REST→SOAP call, manages cache, enforces fault mapping | Reads config from `catalog-sync.xml` via `PolicyXmlReader`; delegates to `SessionHandleClient` and `CatalogSoapClient`; stores in `HandleCursorCache` |
| `SessionHandleClient.java` | INV-CS-01 | REST client — step 1 of chained call, fetches session handle | Reads endpoint from `config.properties`; returns `SessionHandle` used by `CatalogSoapClient` |
| `CatalogSoapClient.java` | INV-CS-01, INV-CS-02, INV-CS-03 | SOAP client — step 2 of chained call, starts catalog session with handle | Reads endpoint from `config.properties`; builds SOAP envelope matching `catalog.wsdl`; parses response matching `catalog.xsd` field names |
| `HandleCursorCache.java` | INV-CS-04, INV-CS-05 | Hand-rolled synchronized HashMap cache with parent-child cascade | Standalone — no XML dependency, but TTL values originate from `catalog-sync.xml` via handler |
| `PolicyXmlReader.java` (catalog) | INV-X-01, INV-CS-04 | DOM parser for WS-Policy XML configuration | Reads `catalog-sync.xml`; element names (`timeout`, `cacheTtl`) and attribute names (`millis`, `parentSeconds`, `childSeconds`) must match XML exactly |
| `CatalogResponse.java` | INV-CS-02, INV-CS-03 | Response model with exact provider field names | Field names (`responseCode`, `handle`, `locale`, `newAlert`) must match `catalog.xsd` element names |
| `SessionHandle.java` | INV-CS-01, INV-CS-04 | Session handle model with TTL-based expiry | Used as parent entry in `HandleCursorCache` |
| `CatalogCursor.java` | INV-CS-04 | Paged cursor model — child of session handle | Tracks `parentHandle` for cascade relationship |
| `BundleActivator.java` (catalog) | — | OSGi lifecycle stub | Instantiates and initializes `CatalogSyncPolicyHandler` |
| `PolicyHandler.java` (catalog) | — | Fictional Akana base class | Abstract base extended by `CatalogSyncPolicyHandler` |

### XML / Config Files

| File | Invariants | Role | Cross-Artifact Dependencies |
|------|-----------|------|----------------------------|
| `catalog-sync.xml` | INV-X-01, INV-X-02, INV-CS-02, INV-CS-04 | WS-Policy XML — timeout, cache TTL, fault mapping | Element `<lg:timeout millis="30000"/>` read by `PolicyXmlReader.readTimeoutMillis()`; `<lg:cacheTtl>` read by `readParentTtlSeconds()` and `readChildTtlSeconds()`; `<lg:faultMapping>` enforced by handler |
| `catalog.wsdl` | INV-CS-01, INV-CS-02, INV-CS-03 | SOAP service contract | Defines `startCatalogSessionWithHandle` operation; imports `catalog.xsd`; `CatalogSoapClient` builds SOAP envelope matching this WSDL |
| `catalog.xsd` | INV-CS-02, INV-CS-03 | XML Schema — defines exact field names | `responseCode`, `handle`, `locale`, `newAlert` elements must match Java model field names and SOAP response parsing |
| `config.properties` (catalog) | INV-CS-01 | Hardcoded endpoints | `catalog.handle.endpoint` used by `SessionHandleClient`; `catalog.soap.endpoint` used by `CatalogSoapClient` |
| `bundle-descriptor.xml` (catalog) | INV-X-01 (indirectly) | OSGi service registration — Akana platform | Removed. References `CatalogSyncHandler`, `catalog-sync.xml`, and `catalog.wsdl`. Replaced by Spring component scanning. |
| `deployment.xml` (catalog) | INV-X-01 (indirectly) | Akana deployment metadata | Removed. Binds policy to service. Replaced by Spring Boot config. |
| `MANIFEST.MF` (catalog) | — | OSGi manifest | Removed. Replaced by Maven dependency management. |

---

## Per-File Detail: Provider Fetch Connector

### Java Source Files

| File | Invariants | Role | Cross-Artifact Dependencies |
|------|-----------|------|----------------------------|
| `FetchPolicyHandler.java` | INV-X-01, INV-X-02, INV-PF-01, INV-PF-02, INV-PF-03, INV-PF-04, INV-PF-05 | Main orchestrator — decides PUT vs POST, enforces quota, handles response | Reads config from `provider-fetch.xml` via `PolicyXmlReader`; reads preferred verb from `config.properties`; delegates to `LegacyFetchClient` and `IpBoundQuotaCache` |
| `LegacyFetchClient.java` | INV-PF-01, INV-PF-04 | HTTP client with dual request shapes | Reads endpoint from `config.properties`; `fetchViaPut()` and `fetchViaPost()` correspond to operations in `fetch-rest.xml` |
| `IpBoundQuotaCache.java` | INV-PF-02, INV-PF-03, INV-PF-05 | IP-bound rolling window quota + Jedis reference | Rate limit value originates from `provider-fetch.xml`; Jedis imports from `pom.xml` dependency |
| `IsoExpiryParser.java` | INV-PF-04 | ISO-8601 timestamp parser with known Z-handling bug | Standalone — parses `expiresIn` field from `FetchResponse` |
| `PolicyXmlReader.java` (fetch) | INV-X-01, INV-PF-02 | DOM parser for WS-Policy XML configuration | Reads `provider-fetch.xml`; element names (`timeout`, `rateLimit`) and attribute names (`millis`, `perIpPer24h`) must match XML exactly |
| `FetchRequest.java` | INV-PF-01 | Request model — same fields for both PUT and POST | Fields `account`, `region`, `brandID` used as query params (PUT) or JSON body (POST) |
| `FetchResponse.java` | INV-PF-04 | Response model with raw ISO timestamp | `expiresIn` stored as String, parsed by `IsoExpiryParser` |
| `BundleActivator.java` (fetch) | — | OSGi lifecycle stub | Instantiates and initializes `FetchPolicyHandler` |
| `PolicyHandler.java` (fetch) | — | Fictional Akana base class (duplicate) | Abstract base extended by `FetchPolicyHandler` |

### XML / Config Files

| File | Invariants | Role | Cross-Artifact Dependencies |
|------|-----------|------|----------------------------|
| `provider-fetch.xml` | INV-X-01, INV-X-02, INV-PF-02 | WS-Policy XML — timeout, rate limit, fault mapping | `<lg:timeout millis="30000"/>` read by `PolicyXmlReader.readTimeoutMillis()`; `<lg:rateLimit perIpPer24h="24"/>` read by `readRateLimitPerIp()`; `<lg:faultMapping>` enforced by handler |
| `fetch-rest.xml` | INV-PF-01 | REST service descriptor — declares both PUT and POST operations | Two `<resource>` entries for path `/v1/data/fetch` with methods PUT and POST; corresponds to `fetchViaPut()` and `fetchViaPost()` in `LegacyFetchClient` |
| `config.properties` (fetch) | INV-PF-01 | Hardcoded endpoints and preferred verb | `fetch.provider.endpoint` used by `LegacyFetchClient`; `fetch.preferred.verb` used by `FetchPolicyHandler` |
| `bundle-descriptor.xml` (fetch) | INV-X-01 (indirectly) | OSGi service registration — Akana platform | Removed. References `FetchPolicyHandler`, `provider-fetch.xml`, and `fetch-rest.xml`. Replaced by Spring component scanning. |
| `deployment.xml` (fetch) | INV-X-01 (indirectly) | Akana deployment metadata | Removed. Binds policy to service. Replaced by Spring Boot config. |
| `MANIFEST.MF` (fetch) | — | OSGi manifest | Removed. Replaced by Maven dependency management. |

---

## Cross-Artifact Invariant Traces

These traces show how each invariant spans multiple artifact types. This is what makes this an API integration transformation, not just a Java upgrade.

### Trace 1: INV-CS-01 (Chained Call)
```
config.properties (endpoints)
  → SessionHandleClient.java (REST call, step 1)
    → returns SessionHandle.handle value
      → CatalogSoapClient.java (SOAP call, step 2, handle in envelope body)
        → catalog.wsdl (defines startCatalogSessionWithHandle operation)
          → catalog.xsd (defines request/response schemas)
```

### Trace 2: INV-CS-02 + INV-CS-03 (Field Name Contract)
```
catalog.xsd
  defines: <xs:element name="responseCode">, <xs:element name="handle">,
           <xs:element name="locale">, <xs:element name="newAlert">
  ↕
CatalogResponse.java
  fields: responseCode, handle, locale, newAlert
  method: isSuccess() → responseCode == 0
  ↕
CatalogSoapClient.parseSoapResponse()
  parses: getElementText(doc, "responseCode"), getElementText(doc, "handle"), etc.
  ↕
catalog-sync.xml
  fault mapping: <lg:rule providerCode="0" outcome="success"/>
```

### Trace 3: INV-CS-04 (Cache Cascade)
```
catalog-sync.xml
  config: <lg:cacheTtl parentSeconds="3600" childSeconds="900"/>
  ↕
PolicyXmlReader.java
  reads: readParentTtlSeconds(), readChildTtlSeconds()
  ↕
CatalogSyncPolicyHandler.java
  stores: parentTtlSeconds, childTtlSeconds → passed to cache operations
  ↕
HandleCursorCache.java
  enforces: getHandle() checks parent expiry → invalidateChildrenOfInternal()
  relationship: handles map (parent) → cursorsByParent map (children)
```

### Trace 4: INV-PF-01 (Dual Shapes)
```
fetch-rest.xml
  declares: PUT /v1/data/fetch (query params: account, region, brandID)
  declares: POST /v1/data/fetch (JSON body: account, region, brandID)
  ↕
LegacyFetchClient.java
  implements: fetchViaPut() — builds URL with query params
  implements: fetchViaPost() — builds JSON body
  ↕
FetchRequest.java
  model: account, region, brandID (same fields for both shapes)
  ↕
config.properties
  setting: fetch.preferred.verb=PUT (selects default shape)
  ↕
FetchPolicyHandler.java
  decides: if "POST" → fetchViaPost(), else → fetchViaPut()
```

### Trace 5: INV-PF-04 (Timestamp Bug)
```
Provider API response
  field: "expiresIn": "2026-04-20T13:13:15.686Z"
  ↕
LegacyFetchClient.parseResponse()
  extracts: expiresIn as raw String
  ↕
FetchResponse.java
  stores: expiresIn as String field
  ↕
IsoExpiryParser.java
  parses: SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSSZ")
  BUG: 'Z' pattern expects "+0000" not literal "Z"
  ↕
IpBoundQuotaCache.get()
  calls: IsoExpiryParser.isExpired(response.getExpiresIn())
```

### Trace 6: INV-X-01 (Policy Configuration)
```
catalog-sync.xml / provider-fetch.xml
  elements: <lg:timeout millis="30000"/>, <lg:cacheTtl>, <lg:rateLimit>
  ↕
PolicyXmlReader.java (both modules)
  DOM parsing: getElementsByTagNameNS(), getAttribute()
  element names and attribute names MUST match XML
  ↕
*PolicyHandler.java (both modules)
  stores: timeoutMillis, parentTtlSeconds, childTtlSeconds, rateLimitPerIp
  applies: to HTTP client timeouts, cache TTLs, quota limits
```

### Trace 7: Akana Platform Binding (OSGi Service Registration)
```
MANIFEST.MF
  declares: Bundle-Activator: com.acme.demo.catalog.BundleActivator
  declares: Import-Package: org.osgi.framework, javax.xml.ws, org.apache.commons.httpclient, ...
  ↕
BundleActivator.java
  lifecycle: start() → new CatalogSyncPolicyHandler() → init()
  lifecycle: stop() → policyHandler.destroy()
  ↕
bundle-descriptor.xml
  binds: com.acme.demo.catalog.CatalogSyncHandler → com.akana.policy.PolicyHandler interface
  references: akana/policy/catalog-sync.xml (policy config)
  references: akana/service/catalog.wsdl (SOAP contract)
  ↕
deployment.xml
  attaches: catalog-sync.xml policy → CatalogService
  configures: auto-start=true, start-level=10
```

This trace shows the Akana platform coupling that is removed during migration — OSGi lifecycle, service registration, policy attachment, and deployment configuration are all replaced by Spring Boot equivalents.

---

## Migration Coverage by Artifact Layer

| Layer | Artifact Count | Migration Action | Java Tool Coverage |
|-------|---------------|-----------------|-------------------|
| Akana Platform (Layer 1) | 10 files + 2 WS-Policy XML + 2 PolicyXmlReader | Removed — replaced by Spring Boot equivalents | None — no Java tool understands OSGi/Akana |
| Provider API Contract (Layer 2) | 1 WSDL, 1 XSD, 1 REST descriptor, 2 config.properties, 3 model classes | Preserved — implementation modernized (WSDL→codegen, REST desc→OpenAPI) | Partial — tools can update Java models but miss XSD/WSDL correlation |
| Java Implementation (Layer 3) | 6 handler/client/cache classes | Modernized — libraries, patterns, language features upgraded with invariant constraints | Partial — tools can upgrade syntax but miss behavioral invariants tied to Layers 1 and 2 |

Total: 28 artifacts across 3 layers. A Java upgrade tool covers ~20% of the migration surface. ATX covers 100%.
