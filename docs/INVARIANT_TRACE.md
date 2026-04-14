# Invariant Trace — Production Examples to Demo Code to Expected Tests

**Purpose**: Per-invariant traceability from original production examples through our re-skinned demo code to ATX-generated tests that validate preservation.

---

## How to Read This Table

| Column | Description |
|--------|-------------|
| **ID** | Invariant identifier (INV-CS-01, etc.) |
| **Source** | Which production example this came from |
| **Original Wording** | Paraphrased description from the original example (auth domain) |
| **Re-Skinned Wording** | Our demo version (business domain) |
| **Code Location** | File path + method/element where invariant is encoded |
| **Expected ATX Test** | Test that ATX should generate to validate this invariant post-modernization |

---

## Catalog Sync Connector Invariants

| **ID** | **Source** | **Original Wording (Paraphrased)** | **Re-Skinned Wording (Demo)** | **Code Location** | **Expected ATX-Generated Test** |
|--------|------------|---------------------------------------|--------------------------------|-------------------|----------------------------------|
| **INV-CS-01** | Production Example 1 | Two-step OAuth flow: first call fetches token from `/token` endpoint; second call exchanges token for session handle via SOAP `getSessionHandle` operation. The handle from step 1 is passed as a SOAP header in step 2. | Two-step catalog flow: first call (REST) fetches session handle from `/session-handle/issue`; second call (SOAP) uses handle in `startCatalogSessionWithHandle` operation to retrieve paged catalog data. | `CatalogSyncPolicyHandler.handleRequest()` lines 68-96<br>`SessionHandleClient.fetchHandle()` lines 52-133<br>`CatalogSoapClient.startCatalogSessionWithHandle()` lines 58-89 | **Test**: Mock REST endpoint returns handle "H123". Mock SOAP endpoint expects SOAP body containing `<handle>H123</handle>`. Assert SOAP call is made with correct handle. Assert no SOAP call if REST fetch fails. |
| **INV-CS-02** | Production Example 1 | OAuth token response carries `status` field. Success when `status == "OK"`. Field name must be exact match (case-sensitive). Any other value is failure. | Catalog response carries `responseCode` field. Success when `responseCode == 0`. Field name must be exact match. Any non-zero value is failure. | `CatalogResponse.isSuccess()` line 73<br>`catalog.xsd` line 31 (element `<responseCode>`)<br>`CatalogSoapClient.parseSoapResponse()` line 144 | **Test**: Mock SOAP response with `<responseCode>0</responseCode>`. Assert `isSuccess()` returns `true`. Mock with `<responseCode>1</responseCode>`. Assert `isSuccess()` returns `false`. Assert exception thrown if field missing or renamed. |
| **INV-CS-03** | Production Example 1 | OAuth session handle response must carry exact fields: `handle`, `locale`, `alertFlag`. Parser expects these exact names (not `sessionHandle`, not `localeCode`, not `hasAlert`). Missing any field is a contract violation. | Catalog session response must carry exact fields: `handle`, `locale`, `newAlert`. Parser expects exact names. Missing any field is contract violation. | `CatalogResponse` fields lines 20-23<br>`catalog.xsd` lines 33-35<br>`CatalogSoapClient.parseSoapResponse()` lines 154-162 | **Test**: Mock SOAP response with all three fields. Assert all are parsed. Mock response with `sessionHandle` instead of `handle`. Assert parsing fails or returns null. Validate XSD schema enforces exact field names. |
| **INV-CS-04** | Production Example 1 | OAuth tokens are cached with TTL T1. Session handles derived from tokens are cached with TTL T2 < T1. When a token expires (or is force-evicted), **all derived session handles MUST be invalidated immediately**, even if T2 has not elapsed. This prevents stale handles from being used with expired tokens. | Catalog session handles are cached with TTL Tparent. Paged cursors derived from handles are cached with TTL Tchild < Tparent. When a session handle expires (or is force-evicted), **all derived cursors MUST be invalidated immediately**, even if Tchild has not elapsed. This prevents stale cursors from querying with expired sessions. | `HandleCursorCache.getHandle()` lines 54-66 (expiry check + cascade call)<br>`HandleCursorCache.invalidateChildrenOfInternal()` lines 133-138 (cascade logic)<br>`catalog-sync.xml` lines 21-22 (TTL config) | **Test**: Create cache with parent TTL=2 seconds, child TTL=10 seconds. Store parent handle. Store 3 child cursors derived from that parent. Wait 3 seconds (parent expires, children still valid by TTL alone). Call `getCursor(parentKey, childId)`. **Assert it returns `null`** because parent expiry triggered cascade invalidation. Verify all 3 children are invalidated. |
| **INV-CS-05** | Production Example 1 | Token cache is hand-rolled using synchronized HashMap (no Guava, no Caffeine, no external lib). Cascade invalidation is implemented via manual iteration + removal. Replacement cache must preserve this cascade behavior even if using a different library. | Catalog cache is hand-rolled using synchronized HashMap (no external lib). Cascade invalidation is manual. Replacement cache (e.g., Caffeine) must preserve cascade behavior. | `HandleCursorCache` entire class (lines 1-148)<br>Specifically: `Map handles` line 32, `Map cursorsByParent` line 33, `synchronized` blocks throughout | **Test**: Same as INV-CS-04 test (validates cascade semantics). Additionally: after ATX replaces HashMap with Caffeine, verify that Caffeine's `removalListener` is wired and that listener calls `childCache.invalidateAll()`. Mock the listener, trigger parent eviction, assert listener was invoked with parent key. |

---

## Provider Fetch Connector Invariants

| **ID** | **Source** | **Original Wording (Paraphrased)** | **Re-Skinned Wording (Demo)** | **Code Location** | **Expected ATX-Generated Test** |
|--------|------------|---------------------------------------|--------------------------------|-------------------|----------------------------------|
| **INV-PF-01** | Production Example 2 | OAuth token fetch supports two request formats for the same logical operation: (A) `GET /token?grant_type=client_credentials&client_id=X`, (B) `POST /token` with JSON body `{"grant_type":"client_credentials","client_id":"X"}`. Both call same backend. Both return same response shape. Client must support both because different upstream systems use different formats. | Provider data fetch supports two request formats: (A) `PUT /v1/data/fetch?account=X&region=Y&brandID=Z`, (B) `POST /v1/data/fetch` with JSON body `{"account":"X","region":"Y","brandID":"Z"}`. Both call same backend. Both return same response shape. | `LegacyFetchClient.fetchViaPut()` lines 52-89<br>`LegacyFetchClient.fetchViaPost()` lines 94-133<br>`fetch-rest.xml` lines 13-48 (dual endpoint definitions)<br>`FetchPolicyHandler` lines 110-119 (verb selection) | **Test**: Mock provider endpoint. Call `fetchViaPut(request)`. Verify HTTP PUT sent with query params `?account=...&region=...&brandID=...`. Call `fetchViaPost(request)`. Verify HTTP POST sent with JSON body. Assert both return identical `FetchResponse` object. Validate that `FetchPolicyHandler` correctly selects PUT vs POST based on `preferredVerb` config. |
| **INV-PF-02** | Production Example 2 | OAuth token fetch is rate-limited per client IP: max 50 tokens per IP per 24 hours. Counter is IP-keyed. Exceeding quota returns HTTP 429. Quota is checked **before** calling token endpoint (not after). | Provider data fetch is rate-limited per client IP: max 24 fetches per IP per 24 hours (default, configurable). Counter is IP-keyed. Exceeding quota throws exception. Quota is checked **before** calling provider endpoint. | `IpBoundQuotaCache.tryAcquire()` lines 50-85<br>`provider-fetch.xml` line 20 (`<rateLimit perIpPer24h="24"/>`)<br>`PolicyXmlReader.readRateLimitPerIp()` lines 89-104<br>`FetchPolicyHandler.handleRequest()` line 100 (quota check) | **Test**: Set quota to 3 per IP per 24h. Record 3 fetches for IP `192.168.1.100`. Call `tryAcquire("192.168.1.100")`. Assert returns `false` (quota exhausted). Call `tryAcquire("192.168.1.101")`. Assert returns `true` (different IP, quota available). Verify quota value is read from policy XML. |
| **INV-PF-03** | Production Example 2 | Token fetch quota uses **rolling 24-hour window**, NOT calendar day. Implementation: store timestamps of all fetches per IP. When checking quota, prune timestamps older than 24 hours from current time, then count remaining. If count < max, allow. This is NOT "reset at midnight UTC." | Provider fetch quota uses **rolling 24-hour window**, NOT calendar day. Implementation: store timestamps of fetches per IP. Prune entries older than 24 hours, count remaining. | `IpBoundQuotaCache.tryAcquire()` lines 66-73 (prune logic: `if (timestamp < cutoff) remove`)<br>Line 61: `long cutoff = now - WINDOW_MILLIS` (24h in millis) | **Test**: Record fetch at T=0 for IP `192.168.1.100`. Wait 23 hours. Record another fetch (count=2). Wait 2 more hours (T=25h). Call `tryAcquire("192.168.1.100")`. Assert count is 1 (first fetch pruned because > 24h old, second fetch still within window). Verify this is rolling, not calendar-day reset. |
| **INV-PF-04** | Production Example 2 | OAuth token response carries `expires_at` field with ISO-8601 timestamp (e.g., `"2024-03-15T14:30:00.123Z"`). Parsing uses `SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSSZ")`. **Known bug**: This format does NOT correctly handle trailing `Z` (UTC indicator). The `Z` in the pattern is a literal match, not timezone. Should use `"yyyy-MM-dd'T'HH:mm:ss.SSS'Z'"` (Z as literal) or Java 8+ `DateTimeFormatter.ISO_INSTANT`. Bug is kept because providers send `Z` and workaround exists (manual replacement). | Provider fetch response carries `expiresIn` field with ISO-8601 timestamp (e.g., `"2026-04-20T13:13:15.686Z"`). Parsing uses `SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSSZ")`. **Known bug**: Same Z-handling issue. Bug is intentionally preserved in demo. | `IsoExpiryParser` line 23 (format string)<br>`IsoExpiryParser.parseExpiryTimestamp()` lines 29-44<br>`FetchResponse.expiresIn` field line 23 (String, not Date)<br>Comment lines 16-22 documenting bug | **Test**: Parse valid ISO string `"2026-04-20T13:13:15.686Z"`. Assert parsing **fails or returns incorrect Date** (proving bug exists). After ATX fix (using `DateTimeFormatter.ISO_INSTANT`), re-run test. Assert parsing succeeds and returns correct `Instant`. Verify ATX documents the fix in commit message or code comment. |
| **INV-PF-05** | Production Example 2 | Token cache references Redis via Jedis 2.x library. `JedisPool` is declared and initialized. Calls to `jedis.get(key)` and `jedis.setex(key, ttl, value)` exist in code. **However, in test/stage environments, Redis is not available, so actual storage falls back to in-memory HashMap.** The Jedis shape must remain visible for production deployment where Redis IS available. | Provider fetch cache references Redis via Jedis 2.x library. `JedisPool` field is declared but **not connected** (set to `null` in demo). Actual storage is in-memory HashMap. Jedis import and method call shapes (`jedis.get`, `jedis.setex`) are preserved in stub method `demonstrateJedisShape()` so ATX can reason about intended usage pattern. | `IpBoundQuotaCache` lines 8-9 (Jedis imports)<br>Line 30 (`JedisPool jedisPool = null`)<br>Lines 119-131 (`demonstrateJedisShape()` stub with `jedis.get/setex` calls)<br>Comment line 34: "wired but not connected - synthetic" | **Test**: Verify `IpBoundQuotaCache` imports `redis.clients.jedis.*`. Verify `JedisPool` field exists (even if null). After ATX modernization (if ATX proposes real Redis connection), verify that `JedisPool` is initialized with config from `application.yml`. Verify `get/setex` calls are replaced with Spring Cache abstraction or Jedis 4+ API. If ATX proposes removing Jedis entirely, verify dead code is eliminated and comments explain why. |

---

## Cross-Cutting Invariants (Both Connectors)

| **ID** | **Source** | **Original Wording (Paraphrased)** | **Re-Skinned Wording (Demo)** | **Code Location** | **Expected ATX-Generated Test** |
|--------|------------|---------------------------------------|--------------------------------|-------------------|----------------------------------|
| **INV-X-01** | Cross-cutting (both examples) | Policy handler reads timeout value from WS-Policy XML at startup using DOM parser (`DocumentBuilderFactory`). XML element name and Java method name must agree. Timeout is applied to HTTP client. If XML parsing fails, default timeout (30000ms) is used. | Policy handler reads timeout value from WS-Policy XML at startup. Element `<timeout millis="30000"/>` is parsed via `PolicyXmlReader.readTimeoutMillis()`. Value is applied to HTTP client connection timeout. | **Catalog-sync**: `PolicyXmlReader.readTimeoutMillis()` lines 60-78<br>`catalog-sync.xml` line 20<br>**Provider-fetch**: `PolicyXmlReader.readTimeoutMillis()` lines 60-78<br>`provider-fetch.xml` line 20 | **Test**: Mock WS-Policy XML with `<timeout millis="5000"/>`. Instantiate `PolicyXmlReader`. Call `readTimeoutMillis()`. Assert returns `5000`. Mock XML with missing `<timeout>` element. Assert returns default `30000`. After ATX modernization (if timeout moved to YAML), verify value is read from `application.yml` and applied to HTTP client builder. |
| **INV-X-02** | Cross-cutting (both examples) | WS-Policy XML declares fault mapping rules: `<faultMapping><rule providerCode="OK" outcome="success"/><rule default="true" outcome="failure"/></faultMapping>`. Java handler enforces: if provider response has `providerCode="OK"`, treat as success; otherwise failure. Exact code values are contract-specific. | WS-Policy XML declares fault mapping: `<rule providerCode="0" outcome="success"/>`, `<rule default="true" outcome="failure"/>`. Java handler enforces: if `responseCode == 0`, success; otherwise failure. | **Catalog-sync**: `catalog-sync.xml` lines 23-28<br>`CatalogSyncPolicyHandler.handleRequest()` line 91 (`if (!catalogResponse.isSuccess())`)<br>**Provider-fetch**: `provider-fetch.xml` lines 23-27<br>`FetchPolicyHandler.handleRequest()` line 103 (quota failure mapped to exception) | **Test**: Mock provider response with `responseCode=0`. Assert handler treats as success. Mock with `responseCode=1`. Assert handler throws exception or returns error. Verify fault mapping rule from XML is correctly enforced in Java. After ATX modernization (if fault mapping moves to Java enum or config class), verify behavior is identical. |

---

## Test Generation Strategy for ATX

For each invariant, ATX should generate:

1. **Unit test** validating the invariant in isolation (e.g., cache cascade behavior without hitting real HTTP endpoints)
2. **Integration test** validating the invariant in context (e.g., full request flow through handler → client → mock provider)
3. **Regression test** ensuring the invariant holds after modernization (same inputs → same outputs, even if implementation is different)

### Example: INV-CS-04 Test Suite

**Unit Test**: `HandleCursorCacheTest.testParentExpiryInvalidatesChildren()`
- Mocks: None (pure cache logic)
- Setup: Cache with parent TTL=2s, child TTL=10s
- Action: Store parent, store 3 children, wait 3s, retrieve child
- Assert: `getCursor()` returns `null` (cascade fired)

**Integration Test**: `CatalogSyncPolicyHandlerIntegrationTest.testHandleExpiryInvalidatesCursors()`
- Mocks: Mock REST endpoint, mock SOAP endpoint
- Setup: Handler with real cache, mocked clients
- Action: Fetch handle (stores in cache), fetch catalog (stores cursors), mock time advance 1 hour, re-fetch catalog
- Assert: New handle is fetched (old handle expired + children invalidated)

**Regression Test**: `CatalogSyncPolicyHandlerRegressionTest.testCascadePreservedAfterCaffeineUpgrade()`
- Runs same integration test as above
- Validates that Caffeine-based cache exhibits identical cascade behavior
- Fails if cascade is broken during modernization

---

## Traceability Matrix Summary

| **Invariant Category** | **Count** | **Connectors** | **ATX Test Coverage** |
|------------------------|-----------|----------------|-----------------------|
| Catalog-Sync Specific  | 5         | catalog-sync-connector | 5 unit + 3 integration + 2 regression = 10 tests |
| Provider-Fetch Specific | 5        | provider-fetch-connector | 5 unit + 3 integration + 2 regression = 10 tests |
| Cross-Cutting          | 2         | Both connectors | 2 unit + 2 integration (shared) = 4 tests |
| **Total**              | **12**    | **2 connectors** | **24 generated tests** |

---

## Validation Checklist for Review

When reviewing ATX-generated tests, they should verify:

- [ ] Each invariant has at least one test that directly validates it
- [ ] Test names clearly reference invariant IDs (e.g., `testINV_CS_04_ParentExpiryInvalidatesChildren`)
- [ ] Tests use realistic values (TTLs, quota limits, timestamps) matching production config
- [ ] Tests document **why** the invariant matters (comments explain production risk if broken)
- [ ] Regression tests prove modernized code behaves identically to legacy code for invariant-critical paths
- [ ] Integration tests cover end-to-end flows, not just isolated units

---

**End of Invariant Trace**
