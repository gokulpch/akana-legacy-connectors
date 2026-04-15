# Invariant Catalog

This document defines the 12 business invariants that MUST be preserved during transformation. Each invariant represents an API integration contract that spans multiple artifact types (Java, XML, XSD, WSDL). Breaking any invariant silently breaks the integration with external provider APIs.

---

## Why These Invariants Prove This Is API Transformation

These invariants exist at three distinct layers. A Java upgrade tool only sees Layer 3. ATX must reason across all three.

### Layer 1: Akana Platform Contracts (what couples the connector to the gateway)

The OSGi lifecycle (`BundleActivator`), service registration (`bundle-descriptor.xml`), deployment binding (`deployment.xml`), and policy attachment (`catalog-sync.xml` / `provider-fetch.xml`) are Akana-specific platform contracts. They define HOW the connector plugs into the gateway runtime. Migrating to standalone services means removing this entire Akana integration surface and replacing it with Spring Boot equivalents — OSGi service model becomes Spring component scanning, WS-Policy configuration becomes externalized YAML, Akana deployment descriptors become Spring Boot application packaging.

No Java refactoring tool understands OSGi service registration semantics or WS-Policy XML as a configuration source.

### Layer 2: Provider API Contracts (what couples the connector to external APIs)

The WSDL, XSD, REST descriptors, and the field-name contracts they enforce are provider-owned. The external API returns `responseCode`, `handle`, `locale`, `newAlert` — those names are not our choice. The SOAP operation `startCatalogSessionWithHandle` is defined by the provider's WSDL. The dual PUT/POST shapes exist because the provider's API supports both.

These contracts survive the transformation unchanged. The implementation changes; the contract doesn't.

### Layer 3: Java Implementation Patterns (what a Java tool can partially address)

The synchronized HashMap, the SimpleDateFormat bug, the StringBuffer SOAP builder, the Apache HttpClient 3.1 — these are Java-level concerns. A tool like OpenRewrite can modernize the syntax. But it cannot know that the HashMap has cascade semantics (Layer 2 dependency), that the SimpleDateFormat bug is a provider timestamp quirk (Layer 2), or that the timeout value comes from WS-Policy XML (Layer 1).

The invariants below are tagged with their primary layer to make this distinction visible.

---

## Catalog Sync Connector Invariants

### INV-CS-01: Chained Two-Step Call
**Layer: Provider API Contract + Akana Platform**

The connector implements a mandatory two-step chained call sequence:

1. REST call to fetch a session handle (first step)
2. SOAP `startCatalogSessionWithHandle` using that handle as input (second step)

The handle value from step 1 flows directly into the SOAP request body of step 2. This is an API orchestration pattern — breaking the chain or reordering the steps breaks the provider integration.

**Artifacts involved:**
- `SessionHandleClient.fetchHandle()` — REST call (step 1)
- `CatalogSoapClient.startCatalogSessionWithHandle(handle)` — SOAP call (step 2)
- `CatalogSyncPolicyHandler.handleRequest()` — orchestrates both steps
- `catalog.wsdl` — defines the SOAP operation
- `config.properties` — contains both endpoints

### INV-CS-02: Response Envelope Success Condition
**Layer: Provider API Contract (field name enforced by provider XSD)**

Success is determined by `responseCode == 0`. The field name MUST be exactly `responseCode` in:

- Java model: `CatalogResponse.getResponseCode()` and `CatalogResponse.isSuccess()`
- XSD schema: `<xs:element name="responseCode" type="xs:int"/>`
- WS-Policy XML fault mapping: `<lg:rule providerCode="0" outcome="success"/>`

Renaming this field in Java without updating the XSD and fault mapping breaks SOAP unmarshalling and fault detection.

### INV-CS-03: Response Envelope Required Fields
**Layer: Provider API Contract (field names enforced by provider XSD)**

The response envelope MUST carry these fields with exact names:

| Field | Java Accessor | XSD Element |
|-------|--------------|-------------|
| `handle` | `CatalogResponse.getHandle()` | `<xs:element name="handle" type="xs:string"/>` |
| `locale` | `CatalogResponse.getLocale()` | `<xs:element name="locale" type="xs:string"/>` |
| `newAlert` | `CatalogResponse.isNewAlert()` | `<xs:element name="newAlert" type="xs:boolean"/>` |

These names are provider-defined. The external SOAP service returns these exact field names, and the XSD schema enforces them. Renaming in Java breaks the deserialization contract.

### INV-CS-04: Parent-Child TTL Cascade
**Layer: Provider API Contract (session lifecycle) + Akana Platform (TTL config in WS-Policy XML) + Java Implementation (cache logic)**

Session handles are cached with a parent TTL (default 3600s). Paged cursors derived from a handle are cached with a child TTL (default 900s, must be < parent TTL).

CRITICAL CONSTRAINT: When a parent handle expires OR is force-evicted, ALL child cursors derived from it MUST be invalidated immediately, even if their individual TTL has not elapsed.

This prevents stale API calls with expired session credentials. Any cache replacement (e.g., HashMap → Caffeine) MUST preserve this cascade behavior, typically via a RemovalListener or equivalent mechanism.

**Artifacts involved:**
- `HandleCursorCache.getHandle()` — checks parent expiry, triggers cascade
- `HandleCursorCache.invalidateChildrenOfInternal()` — removes all children of a parent
- `catalog-sync.xml` — `<lg:cacheTtl parentSeconds="3600" childSeconds="900"/>`

### INV-CS-05: Hand-Rolled In-Memory Cache
**Layer: Java Implementation (but constrained by INV-CS-04 which is Provider + Platform)**

The cache uses `synchronized` blocks and `HashMap<String, Entry>` with no external caching library. This is a legacy pattern that should be modernized, but the replacement MUST preserve:

- Thread-safe access (synchronized → concurrent data structure or cache library)
- Parent-child relationship tracking
- Cascade invalidation on parent expiry (INV-CS-04)
- TTL-based expiration checking

---

## Provider Fetch Connector Invariants

### INV-PF-01: Dual Coexisting Request Shapes
**Layer: Provider API Contract (provider supports both methods for backward compatibility)**

Two HTTP methods exist for the same logical fetch operation:

**Shape A — PUT with query parameters:**
```
PUT /v1/data/fetch?account=X&region=Y&brandID=Z
```

**Shape B — POST with JSON body:**
```
POST /v1/data/fetch
{"account":"X","region":"Y","brandID":"Z"}
```

Both shapes call the same provider endpoint and return the same response format. This is intentional backward compatibility — removing either shape breaks clients using that HTTP method.

**Artifacts involved:**
- `LegacyFetchClient.fetchViaPut()` — Shape A implementation
- `LegacyFetchClient.fetchViaPost()` — Shape B implementation
- `fetch-rest.xml` — declares both operations on the same path
- `FetchRequest` — same logical fields used by both shapes

### INV-PF-02: Per-IP Fetch Quota
**Layer: Provider API Contract (provider's rate limit terms) + Akana Platform (quota config in WS-Policy XML)**

Maximum N fetches per IP address per 24-hour period (default N=24). The counter MUST be keyed by IP address.

**Artifacts involved:**
- `IpBoundQuotaCache.tryAcquire(ip)` — quota check and acquisition
- `provider-fetch.xml` — `<lg:rateLimit perIpPer24h="24"/>`

### INV-PF-03: Rolling Window (Not Calendar Day)
**Layer: Provider API Contract (provider's rate limit enforcement semantics)**

The 24-hour quota window is a ROLLING window, not a calendar-day reset. Implementation tracks individual request timestamps and evicts entries older than 24 hours from the current time.

This distinction matters because a calendar-day reset would allow burst usage at midnight boundaries. The rolling window enforces a true 24-hour sliding limit.

**Artifacts involved:**
- `IpBoundQuotaCache.tryAcquire()` — prune logic: `cutoff = now - 24h`

### INV-PF-04: ISO-8601 Timestamp with SimpleDateFormat Z-Handling Bug
**Layer: Provider API Contract (provider's timestamp format) + Java Implementation (parser bug)**

The provider response contains an `expiresIn` field as an ISO-8601 string (e.g., `"2026-04-20T13:13:15.686Z"`).

The current parser uses `SimpleDateFormat` with format string `"yyyy-MM-dd'T'HH:mm:ss.SSSZ"`. This format does NOT correctly handle the trailing `Z` in ISO-8601 — the `Z` pattern in SimpleDateFormat expects a timezone offset like `+0000`, not the literal character `Z` meaning UTC.

This is a KNOWN BUG that should be fixed during modernization by replacing with `java.time.Instant.parse()` or `DateTimeFormatter.ISO_INSTANT`. However, the fix must be validated against the provider's actual timestamp format to ensure compatibility.

**Artifacts involved:**
- `IsoExpiryParser.parseExpiryTimestamp()` — buggy parser
- `IsoExpiryParser.ISO_FORMAT` — the format string constant
- `FetchResponse.expiresIn` — raw ISO string field

### INV-PF-05: Jedis 2.x Reference Shape
**Layer: Java Implementation (infrastructure dependency)**

The code imports Jedis 2.x classes and declares a `JedisPool` field, but does NOT actually connect to Redis. The `jedis.get()` and `jedis.setex()` call shapes appear in a `demonstrateJedisShape()` method.

During modernization, this should be upgraded to Lettuce or Spring Data Redis with actual connection support, preserving the get/setex semantics for IP-keyed quota storage.

**Artifacts involved:**
- `IpBoundQuotaCache` — imports `redis.clients.jedis.Jedis` and `redis.clients.jedis.JedisPool`
- `IpBoundQuotaCache.demonstrateJedisShape()` — shows intended usage pattern
- `provider-fetch-connector/pom.xml` — Jedis 2.9.0 dependency

---

## Cross-Cutting Invariants

### INV-X-01: Policy Configuration via DOM Parsing
**Layer: Akana Platform (WS-Policy XML is an Akana convention for connector configuration)**

Every policy handler reads configuration values from its WS-Policy XML file at startup using DOM parsing (`org.w3c.dom`). The XML element names and attribute names MUST match between the Java parser and the XML file.

| Connector | Java Parser | XML Element | Attribute |
|-----------|------------|-------------|-----------|
| Catalog Sync | `PolicyXmlReader.readTimeoutMillis()` | `<lg:timeout>` | `millis="30000"` |
| Catalog Sync | `PolicyXmlReader.readParentTtlSeconds()` | `<lg:cacheTtl>` | `parentSeconds="3600"` |
| Catalog Sync | `PolicyXmlReader.readChildTtlSeconds()` | `<lg:cacheTtl>` | `childSeconds="900"` |
| Provider Fetch | `PolicyXmlReader.readTimeoutMillis()` | `<lg:timeout>` | `millis="30000"` |
| Provider Fetch | `PolicyXmlReader.readRateLimitPerIp()` | `<lg:rateLimit>` | `perIpPer24h="24"` |

When modernizing to Spring `@ConfigurationProperties` + YAML, the same configuration values must be preserved with the same semantic meaning.

### INV-X-02: Fault Mapping Rules
**Layer: Akana Platform (fault mapping declared in WS-Policy XML) + Provider API Contract (provider response codes)**

Every connector declares fault-mapping rules in its WS-Policy XML and enforces them in its Java handler:

**Catalog Sync (`catalog-sync.xml`):**
```xml
<lg:faultMapping>
    <lg:rule providerCode="0" outcome="success"/>
    <lg:rule default="true" outcome="failure"/>
</lg:faultMapping>
```
Enforced in: `CatalogSyncPolicyHandler.handleRequest()` — checks `catalogResponse.isSuccess()` and throws on failure.

**Provider Fetch (`provider-fetch.xml`):**
```xml
<lg:faultMapping>
    <lg:rule providerCode="0" outcome="success"/>
    <lg:rule default="true" outcome="failure"/>
</lg:faultMapping>
```
Enforced in: `FetchPolicyHandler.handleRequest()` — throws on quota exhaustion.

The fault mapping contract means that error handling logic in Java must match the rules declared in XML. Changing one without the other creates a mismatch between declared and actual behavior.
