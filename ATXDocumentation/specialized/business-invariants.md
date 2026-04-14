# Business Invariants — All 12 Invariant IDs

> **Back to**: [README](../README.md) · **Related**: [Cross-Layer Wiring](cross-layer-wiring.md) · [Business Logic](../behavior/business-logic.md) · [Validation Criteria](../migration/validation-criteria.md)

---

## Cross-Connector Invariants (INV-X-*)

### INV-X-01 — Policy Configuration Read via DOM
- **Rule**: Each policy handler MUST read its timeout (and other config) from the WS-Policy XML file at startup using DOM parsing. The XML element name, namespace, and attribute name must match between the XML file and the Java reader method.
- **Implementation**:
  - catalog-sync: `PolicyXmlReader.readTimeoutMillis()` reads `lg:timeout/@millis` from `catalog-sync.xml` (ns: `http://acme.example.com/akana/policy/catalog`)
  - provider-fetch: `PolicyXmlReader.readTimeoutMillis()` reads `lg:timeout/@millis` from `provider-fetch.xml` (ns: `http://acme.example.com/akana/policy/fetch`)
- **Files**: `catalog/util/PolicyXmlReader.java`, `fetch/util/PolicyXmlReader.java`, `catalog-sync.xml`, `provider-fetch.xml`
- **What breaks if violated**: If the namespace, element name, or attribute name changes in Java but not XML (or vice versa), the reader silently returns the hardcoded default. The handler operates with wrong configuration — potentially wrong timeout, wrong TTL, wrong rate limit — with no error logged.

### INV-X-02 — Fault Mapping Consistency
- **Rule**: Non-success responses from external providers MUST be mapped to failures/exceptions per the fault mapping rules declared in the WS-Policy XML.
- **Implementation**:
  - catalog-sync: `CatalogResponse.isSuccess()` returns `responseCode == 0` — matches `<lg:rule providerCode="0" outcome="success"/>` in `catalog-sync.xml`
  - provider-fetch: Quota exhaustion maps to exception in `FetchPolicyHandler.handleRequest()` — matches `<lg:rule default="true" outcome="failure"/>` in `provider-fetch.xml`
- **Files**: `catalog/model/CatalogResponse.java`, `fetch/FetchPolicyHandler.java`, `catalog-sync.xml`, `provider-fetch.xml`
- **What breaks if violated**: If the success condition changes in Java but not XML (or the XML is used by another consumer expecting the documented mapping), gateway callers receive incorrect success/failure signals.

---

## Catalog-Sync Invariants (INV-CS-*)

### INV-CS-01 — Two-Step Chained Call (REST → SOAP)
- **Rule**: The catalog sync operation MUST execute as a two-step chain: (1) REST POST to obtain a session handle, then (2) SOAP POST using that handle. The handle from Step 1 is passed verbatim to Step 2.
- **Implementation**:
  - Step 1: `SessionHandleClient.fetchHandle()` → POST form-urlencoded → returns `SessionHandle`
  - Step 2: `CatalogSoapClient.startCatalogSessionWithHandle(handle.getHandle())` → POST SOAP XML → returns `CatalogResponse`
  - Orchestration: `CatalogSyncPolicyHandler.handleRequest()` calls Step 1 then Step 2
- **Files**: `CatalogSyncPolicyHandler.java`, `SessionHandleClient.java`, `CatalogSoapClient.java`, `catalog.wsdl`
- **What breaks if violated**: If the chain is broken (e.g., SOAP call without a valid handle), the external provider returns an error. If the handle is modified between steps, the session is invalid.

### INV-CS-02 — responseCode Field Name and Success Condition
- **Rule**: The SOAP response MUST contain a field named exactly `responseCode` (matching XSD). Success is defined as `responseCode == 0`.
- **Implementation**:
  - XSD: `<xs:element name="responseCode" type="xs:int"/>` in `catalog.xsd`
  - Java parse: `getElementText(doc, "responseCode")` in `CatalogSoapClient.parseSoapResponse()`
  - Java check: `CatalogResponse.isSuccess()` returns `responseCode == 0`
- **Files**: `CatalogSoapClient.java`, `CatalogResponse.java`, `catalog.xsd`, `catalog-sync.xml`
- **What breaks if violated**: If the field name changes in XSD or Java (e.g., `response_code` vs `responseCode`), parsing fails silently → `responseCode` defaults to 0 → false success. If the success condition changes, valid responses are rejected or invalid responses are accepted.

### INV-CS-03 — Required Response Field Names
- **Rule**: The SOAP response MUST carry fields named exactly `handle`, `locale`, and `newAlert` (matching XSD).
- **Implementation**:
  - XSD: `<xs:element name="handle" type="xs:string"/>`, `<xs:element name="locale" type="xs:string"/>`, `<xs:element name="newAlert" type="xs:boolean"/>` in `catalog.xsd`
  - Java parse: `getElementText(doc, "handle")`, `getElementText(doc, "locale")`, `getElementText(doc, "newAlert")` in `CatalogSoapClient.parseSoapResponse()`
  - Java validation: `catalogResponse.getHandle() == null || catalogResponse.getLocale() == null` in `CatalogSyncPolicyHandler`
- **Files**: `CatalogSoapClient.java`, `CatalogSyncPolicyHandler.java`, `catalog.xsd`
- **What breaks if violated**: If field names change in XSD but not Java (or vice versa), the handler throws "Response missing required fields" and the sync fails.

### INV-CS-04 — Parent-Child Cache Cascade
- **Rule**: When a parent `SessionHandle` expires or is evicted, ALL child `CatalogCursor` objects derived from it MUST be invalidated immediately, even if their individual TTL has not elapsed. Child TTL MUST be less than parent TTL.
- **Implementation**:
  - Cascade trigger: `HandleCursorCache.getHandle()` → if `handle.isExpired()`, calls `invalidateChildrenOfInternal(key)`
  - TTL configuration: `PolicyXmlReader.readParentTtlSeconds()` → 3600s, `readChildTtlSeconds()` → 900s
  - Constraint check: `CatalogSyncPolicyHandler.init()` → `if (childTtlSeconds >= parentTtlSeconds)` logs warning
- **Files**: `HandleCursorCache.java`, `PolicyXmlReader.java`, `CatalogSyncPolicyHandler.java`, `catalog-sync.xml`
- **What breaks if violated**: If cascade is not implemented, child cursors may reference an expired parent → stale cursor data is served to callers. If child TTL >= parent TTL, children outlive their parent → orphaned cursors.

### INV-CS-05 — Hand-Rolled Synchronized Cache
- **Rule**: The cache MUST be implemented using synchronized `HashMap` without any external cache library.
- **Implementation**:
  - `HandleCursorCache` uses `private final Map handles = new HashMap()` and `private final Map cursorsByParent = new HashMap()` with `synchronized` blocks
- **Files**: `HandleCursorCache.java`
- **What breaks if violated**: This is a design constraint, not a business rule. Replacing with an external cache (e.g., Caffeine, Redis) is a valid modernization — but the cascade behavior (INV-CS-04) must be preserved in the new implementation.

---

## Provider-Fetch Invariants (INV-PF-*)

### INV-PF-01 — Dual Request Shapes (PUT / POST)
- **Rule**: The fetch operation MUST support TWO HTTP verb shapes for the same logical operation: PUT with query parameters (Shape A) and POST with JSON body (Shape B). Both shapes use the same fields: `account`, `region`, `brandID`.
- **Implementation**:
  - Shape A: `LegacyFetchClient.fetchViaPut()` → PUT `/v1/data/fetch?account=X&region=Y&brandID=Z`
  - Shape B: `LegacyFetchClient.fetchViaPost()` → POST `/v1/data/fetch` with JSON body `{"account":"X","region":"Y","brandID":"Z"}`
  - Selection: `FetchPolicyHandler.handleRequest()` checks `preferredVerb` from `config.properties`
  - REST descriptor: `fetch-rest.xml` declares both shapes
- **Files**: `LegacyFetchClient.java`, `FetchPolicyHandler.java`, `FetchRequest.java`, `fetch-rest.xml`, `config.properties`
- **What breaks if violated**: If only one shape is available, callers using the other shape get 405 Method Not Allowed. If field names change between shapes (`brandID` vs `brand_id`), the provider rejects the request.

### INV-PF-02 — Per-IP Rate Limit Maximum
- **Rule**: Each client IP is limited to a maximum of N fetches per 24-hour window (default N=24, configured via WS-Policy XML).
- **Implementation**:
  - `IpBoundQuotaCache.tryAcquire()` → `timestamps.size() >= maxFetchesPerIp` → return false
  - Configuration: `PolicyXmlReader.readRateLimitPerIp()` reads `lg:rateLimit/@perIpPer24h` → 24
- **Files**: `IpBoundQuotaCache.java`, `PolicyXmlReader.java`, `provider-fetch.xml`
- **What breaks if violated**: If the limit is not enforced, the external provider may throttle or block the gateway. If the limit is too aggressive, legitimate callers are denied service.

### INV-PF-03 — Rolling Window (Not Calendar Day)
- **Rule**: The 24-hour quota window MUST be a rolling window (based on elapsed time from each request), NOT a calendar-day reset.
- **Implementation**:
  - `IpBoundQuotaCache.tryAcquire()` → `long cutoff = now - WINDOW_MILLIS` → prune timestamps older than cutoff
  - `WINDOW_MILLIS = 24L * 60L * 60L * 1000L` (86,400,000ms)
- **Files**: `IpBoundQuotaCache.java`
- **What breaks if violated**: If reset at midnight instead of rolling, a burst of 24 requests at 23:59 + 24 more at 00:01 would allow 48 requests in 2 minutes, violating the intent of the rate limit.

### INV-PF-04 — ISO-8601 Timestamp Handling (with Known Bug)
- **Rule**: The `expiresIn` field in provider responses is a raw ISO-8601 string (e.g., `"2026-04-20T13:13:15.686Z"`). It MUST be stored as-is in `FetchResponse` and parsed for expiry checks.
- **Implementation**:
  - Storage: `FetchResponse.expiresIn` is `String` (not Date)
  - Parsing: `IsoExpiryParser.parseExpiryTimestamp()` uses `SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSSZ")`
  - **KNOWN BUG**: The `Z` pattern in SimpleDateFormat expects RFC 822 format (`+0000`), not the literal `Z` used in ISO-8601. Input `"2026-04-20T13:13:15.686Z"` fails to parse → returns null → `isExpired()` returns true (fail-safe).
- **Files**: `IsoExpiryParser.java`, `FetchResponse.java`, `LegacyFetchClient.java`
- **What breaks if violated**: The bug means cached responses are always treated as expired → every request triggers a fresh fetch → rate limit is consumed faster. Fixing the bug would allow caching to work correctly.

### INV-PF-05 — Jedis Reference (Not Connected)
- **Rule**: The `IpBoundQuotaCache` imports Jedis 2.9.0 and declares a `JedisPool` field, but does NOT actually connect to Redis. Actual storage uses synchronized `HashMap`.
- **Implementation**:
  - `IpBoundQuotaCache` → `private JedisPool jedisPool = null`
  - `demonstrateJedisShape()` shows `jedis.get()` / `jedis.setex()` patterns but is never called
  - Actual storage: `quotaStore` (HashMap) and `responseCache` (HashMap)
- **Files**: `IpBoundQuotaCache.java`, `config.properties` (redis config keys present but unread)
- **What breaks if violated**: Currently nothing breaks — Jedis is dead code. However, if Redis is needed for distributed quota in production, the Jedis stub shows the intended shape.
