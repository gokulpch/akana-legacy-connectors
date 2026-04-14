> ⚠️ **Early Access**: Behavior documentation is in early access. Please review critically.

# Business Logic — Block-Level Rules per Class

> **Back to**: [README](../README.md) · **Related**: [Workflows](workflows.md) · [Decision Logic](decision-logic.md) · [Business Invariants](../specialized/business-invariants.md) · [Cross-Layer Wiring](../specialized/cross-layer-wiring.md)

---

## catalog-sync-connector

### CatalogSyncPolicyHandler
- **INV-CS-01 — Chained Call Orchestration**: `handleRequest()` orchestrates a two-step call: (1) check cache or fetch session handle via REST, (2) call SOAP service with that handle. The handle from Step 1 is passed verbatim to Step 2.
- **INV-X-01 — Policy Configuration**: `init()` reads timeout, parent TTL, and child TTL from WS-Policy XML via `PolicyXmlReader`. These values configure all subsequent request handling.
- **INV-CS-04 — Cache Cascade Validation**: `init()` logs a warning if `childTtlSeconds >= parentTtlSeconds` — the cascade constraint requires child < parent.
- **INV-CS-02 — Success Validation**: After SOAP call, checks `catalogResponse.isSuccess()` (responseCode == 0). Non-zero code triggers exception with INV-X-02 fault mapping.
- **INV-CS-03 — Required Field Validation**: Verifies `handle` and `locale` are non-null in the SOAP response. Missing fields trigger exception.
- **INV-CS-04 — Child Cursor Storage**: If response contains a cursor, creates a `CatalogCursor` with child TTL and stores it in cache linked to the parent handle.
- **Cache Key Generation**: Uses `"session-" + System.currentTimeMillis()` — simplistic, not production-grade.

### HandleCursorCache
- **INV-CS-05 — Hand-Rolled Cache**: Uses two `synchronized` blocks on raw `HashMap` objects — no external cache library.
- **INV-CS-04 — Parent-Child Cascade**: When `getHandle()` finds an expired handle, it removes the handle AND calls `invalidateChildrenOfInternal()` to remove all child cursors.
- **Null Guard Pattern**: All public methods return `null` or early-return on null inputs.
- **Dual Lock Acquisition**: `invalidateChildrenOf()` acquires locks on both `handles` and `cursorsByParent` in fixed order (handles first).
- **Cursor Retrieval**: `getCursor()` checks both parent existence and individual cursor TTL. Expired cursors are removed via iterator.

### CatalogSoapClient
- **INV-CS-01 — SOAP Envelope Construction**: Builds SOAP XML envelope using `StringBuffer` with hardcoded namespace `http://acme.example.com/akana/service/catalog`. Includes handle, pageSize=50, pageNumber=1.
- **SOAPAction Header**: Sets `SOAPAction: http://acme.example.com/akana/service/catalog/startCatalogSessionWithHandle`.
- **INV-CS-02 — Response Parsing**: DOM parser extracts `responseCode` by tag name; `parseSoapResponse()` uses namespace-aware lookup.
- **INV-CS-03 — Field Extraction**: Extracts `handle`, `locale`, `newAlert`, `cursor`, and `catalogItem` elements by exact namespace+tag name.
- **Byte Array Reading**: `readAllBytes()` reads stream byte-by-byte into an `ArrayList<Byte>` — extremely inefficient.

### SessionHandleClient
- **INV-CS-01 — Handle Fetch**: POST form-urlencoded body `grant_type=session&client_id=catalogsync` to REST endpoint.
- **JSON Parsing**: Crude `indexOf`-based parsing to extract `"handle"` and `"expires_in"` fields from response.
- **Handle Construction**: Creates `SessionHandle` with `issuedAt = System.currentTimeMillis()` and `ttlMillis = expiresIn * 1000L`.

### PolicyXmlReader (catalog-sync)
- **INV-X-01 — Timeout Reading**: `readTimeoutMillis()` looks up `lg:timeout/@millis` in namespace `http://acme.example.com/akana/policy/catalog`. Default: 30000ms.
- **INV-CS-04 — TTL Reading**: `readParentTtlSeconds()` reads `lg:cacheTtl/@parentSeconds` (default 3600). `readChildTtlSeconds()` reads `lg:cacheTtl/@childSeconds` (default 900).
- **Fail-Safe Defaults**: All methods return hardcoded defaults if XML is missing or unparseable.

### Model Classes (CatalogCursor, CatalogResponse, SessionHandle)
- **INV-CS-02 — Success Condition**: `CatalogResponse.isSuccess()` returns `responseCode == 0`.
- **INV-CS-04 — Expiry Check**: Both `SessionHandle.isExpired()` and `CatalogCursor.isExpired()` compute `(now - issuedAtMillis) > ttlMillis`.
- **StringBuffer in toString()**: All models use `StringBuffer` instead of `StringBuilder`.
- **Raw Types**: `CatalogResponse.items` is `List` (raw), `HandleCursorCache` maps are raw `HashMap`.

---

## provider-fetch-connector

### FetchPolicyHandler
- **INV-PF-01 — Dual Shape Selection**: `handleRequest()` checks `preferredVerb` (loaded from config.properties, default "PUT"). If "POST", calls `fetchClient.fetchViaPost()`; otherwise `fetchClient.fetchViaPut()`.
- **INV-PF-02/03 — Quota Enforcement**: Before any fetch, calls `quotaCache.tryAcquire(clientIp)`. If returns false, throws exception (INV-X-02 fault mapping).
- **Cache Check**: After quota passes, checks `quotaCache.get(clientIp)` for cached response. If hit, returns early.
- **INV-X-01 — Policy Configuration**: `init()` reads timeout and rate limit from WS-Policy XML via `PolicyXmlReader`.
- **INV-PF-04 — ISO Timestamp**: Logs raw `expiresIn` from response for audit trail.
- **Mock Client IP**: Hardcoded `"192.168.1.100"` — would come from request context in production.

### IpBoundQuotaCache
- **INV-PF-02 — Quota Max Check**: `tryAcquire()` checks `timestamps.size() >= maxFetchesPerIp`.
- **INV-PF-03 — Rolling Window Prune**: `tryAcquire()` removes all timestamps where `timestamp < (now - 24h)`.
- **INV-PF-05 — Jedis Reference**: Declares `JedisPool jedisPool = null`. `demonstrateJedisShape()` shows `jedis.get()` / `jedis.setex()` usage pattern but is never called.
- **Response Cache Expiry**: `get()` checks `IsoExpiryParser.isExpired(response.getExpiresIn())`. If expired, removes from cache and returns null.
- **Raw Types**: Both `quotaStore` and `responseCache` are raw `HashMap`.
- **Long Boxing**: Uses `new Long(now)` constructor (deprecated in Java 9+).

### LegacyFetchClient
- **INV-PF-01 Shape A — PUT**: `fetchViaPut()` builds URL with query params via `StringBuffer`, sends PUT, parses response.
- **INV-PF-01 Shape B — POST**: `fetchViaPost()` builds JSON body via `StringBuffer` string concatenation, sends POST, parses response.
- **INV-PF-04 — Raw ISO String**: `parseResponse()` extracts `expiresIn` as raw string via crude `indexOf` JSON parsing.
- **JSON Response Fields**: Extracts `cacheKey`, `expiresIn`, and `data` from response.

### IsoExpiryParser
- **INV-PF-04 — KNOWN BUG**: Format string `"yyyy-MM-dd'T'HH:mm:ss.SSSZ"` treats `Z` as RFC 822 timezone (`+0000`), NOT as UTC indicator. Input like `"2026-04-20T13:13:15.686Z"` will fail to parse because the trailing `Z` doesn't match the `Z` pattern (which expects `+0000` or similar).
- **Fail-Safe**: `parseExpiryTimestamp()` returns `null` on any parse error. `isExpired()` returns `true` if timestamp is null (assume expired = safe default).
- **Thread Safety**: Creates new `SimpleDateFormat` per call — mitigates thread-safety issue but is wasteful.

### PolicyXmlReader (provider-fetch)
- **INV-X-01 — Timeout Reading**: Reads `lg:timeout/@millis` in namespace `http://acme.example.com/akana/policy/fetch`. Default: 30000ms.
- **INV-PF-02 — Rate Limit Reading**: Reads `lg:rateLimit/@perIpPer24h`. Default: 24.

### Model Classes (FetchRequest, FetchResponse)
- **INV-PF-01 — Dual Shape Fields**: `FetchRequest` fields (`account`, `region`, `brandID`) are used as query params in PUT and as JSON keys in POST.
- **INV-PF-04 — Raw Timestamp**: `FetchResponse.expiresIn` is `String` (not Date or Instant).
- **Raw Types**: `FetchResponse.payload` is raw `Map`.
