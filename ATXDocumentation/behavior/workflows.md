> ⚠️ **Early Access**: Behavior documentation is in early access. Please review critically.

# Workflows — Application-Level Process Flows

> **Back to**: [README](../README.md) · **Related**: [Business Logic](business-logic.md) · [Behavioral Diagrams](../diagrams/behavioral/) · [Cross-Layer Wiring](../specialized/cross-layer-wiring.md)

---

## Workflow 1: Catalog Sync — Chained REST → SOAP Flow

**Entry Point**: `CatalogSyncPolicyHandler.handleRequest(Object request, Object response)`
**Invariants**: INV-CS-01, INV-CS-02, INV-CS-03, INV-CS-04, INV-X-01, INV-X-02

### Initialization Phase (once at startup)
1. `BundleActivator.start()` → creates `CatalogSyncPolicyHandler` → calls `init()`
2. `init()` → creates `PolicyXmlReader` → reads `catalog-sync.xml` via DOM:
   - `readTimeoutMillis()` → 30000ms (from `lg:timeout/@millis`)
   - `readParentTtlSeconds()` → 3600s (from `lg:cacheTtl/@parentSeconds`)
   - `readChildTtlSeconds()` → 900s (from `lg:cacheTtl/@childSeconds`)
3. Validates cascade constraint: `childTtlSeconds < parentTtlSeconds`
4. Creates `HandleCursorCache`, `SessionHandleClient`, `CatalogSoapClient`

### Request Flow
```
Gateway Request
     │
     ▼
┌─ handleRequest() ──────────────────────────────────────────────────┐
│  1. Generate cache key: "session-" + currentTimeMillis             │
│     │                                                              │
│  2. Cache lookup: cache.getHandle(cacheKey)                        │
│     │                                                              │
│     ├── CACHE HIT → use cached SessionHandle                      │
│     │                                                              │
│     └── CACHE MISS →                                               │
│         │  3. REST call: handleClient.fetchHandle()                │
│         │     POST form-urlencoded → provider REST API             │
│         │     Body: grant_type=session&client_id=catalogsync       │
│         │     Parse JSON: extract "handle" + "expires_in"          │
│         │     Return: SessionHandle(handle, issuedAt, ttlMillis)   │
│         │                                                          │
│         │  4. Null check on handle (fail if null)                  │
│         │  5. Set parent TTL: handle.setTtlMillis(parentTTL*1000)  │
│         │  6. Store: cache.putHandle(cacheKey, handle)             │
│                                                                    │
│  7. SOAP call: soapClient.startCatalogSessionWithHandle(handle)    │
│     POST XML envelope → provider SOAP API                          │
│     SOAPAction header set                                          │
│     Parse DOM: extract responseCode, handle, locale, newAlert,     │
│                cursor, items                                       │
│     │                                                              │
│  8. INV-CS-02: Check catalogResponse.isSuccess()                   │
│     └── responseCode != 0 → throw exception (INV-X-02 fault)      │
│                                                                    │
│  9. INV-CS-03: Check handle != null && locale != null              │
│     └── missing → throw exception                                  │
│                                                                    │
│  10. If cursor present (INV-CS-04):                                │
│      Create CatalogCursor(cursorId, handle, now, childTTL*1000, 0) │
│      Store: cache.putCursor(cacheKey, cursor)                      │
│                                                                    │
│  11. Log audit: handle, locale, newAlert                           │
└────────────────────────────────────────────────────────────────────┘
```

### Cache Cascade Subflow (triggered by Step 2)
When `cache.getHandle()` finds an expired parent:
1. Remove parent handle from `handles` map
2. Call `invalidateChildrenOfInternal(key)`
3. Remove all child cursors from `cursorsByParent` map
4. Return `null` → triggers fresh REST fetch

---

## Workflow 2: Provider Fetch — Dual-Shape Request with Quota

**Entry Point**: `FetchPolicyHandler.handleRequest(Object request, Object response)`
**Invariants**: INV-PF-01, INV-PF-02, INV-PF-03, INV-PF-04, INV-PF-05, INV-X-01, INV-X-02

### Initialization Phase (once at startup)
1. `BundleActivator.start()` → creates `FetchPolicyHandler` → calls `init()`
2. `init()` → creates `PolicyXmlReader` → reads `provider-fetch.xml` via DOM:
   - `readTimeoutMillis()` → 30000ms (from `lg:timeout/@millis`)
   - `readRateLimitPerIp()` → 24 (from `lg:rateLimit/@perIpPer24h`)
3. Loads `preferredVerb` from `config.properties` (default: "PUT")
4. Creates `IpBoundQuotaCache(rateLimitPerIp)`, `LegacyFetchClient`

### Request Flow
```
Gateway Request
     │
     ▼
┌─ handleRequest() ──────────────────────────────────────────────────┐
│  1. Extract client IP (mock: "192.168.1.100")                      │
│     │                                                              │
│  2. INV-PF-02/03: Quota check — quotaCache.tryAcquire(clientIp)   │
│     │                                                              │
│     ├── QUOTA EXHAUSTED → throw exception (INV-X-02 fault)        │
│     │   "Rate limit exceeded for IP: ..."                          │
│     │                                                              │
│     └── QUOTA AVAILABLE →                                          │
│         tryAcquire() internally:                                   │
│         a. Get or create Deque<Long> for this IP                   │
│         b. INV-PF-03: Prune timestamps older than 24h              │
│         c. INV-PF-02: Check size < maxFetchesPerIp                 │
│         d. Add current timestamp to deque                          │
│                                                                    │
│  3. Cache check: quotaCache.get(clientIp)                          │
│     │                                                              │
│     ├── CACHE HIT (not expired) → return early                    │
│     │   INV-PF-04: Check expiry via IsoExpiryParser.isExpired()    │
│     │                                                              │
│     └── CACHE MISS or EXPIRED →                                    │
│         │                                                          │
│  4. Create FetchRequest("ACCT001", "US-EAST", "BRAND-X") (mock)   │
│     │                                                              │
│  5. INV-PF-01: Choose HTTP verb                                    │
│     │                                                              │
│     ├── preferredVerb == "POST" →                                  │
│     │   fetchClient.fetchViaPost(request)                          │
│     │   POST JSON body: {"account":"...","region":"...","brandID":}│
│     │                                                              │
│     └── else (default "PUT") →                                     │
│         fetchClient.fetchViaPut(request)                           │
│         PUT ?account=X&region=Y&brandID=Z                          │
│                                                                    │
│  6. Parse response: extract cacheKey, expiresIn (raw ISO), data    │
│     INV-PF-04: expiresIn stored as raw String                      │
│                                                                    │
│  7. Cache response: quotaCache.recordFetch(clientIp, response)     │
│                                                                    │
│  8. Log audit: response details                                    │
└────────────────────────────────────────────────────────────────────┘
```

### ISO Expiry Check Subflow (triggered by Step 3)
When `quotaCache.get()` retrieves a cached response:
1. Call `IsoExpiryParser.isExpired(response.getExpiresIn())`
2. Parse ISO-8601 string via `SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSSZ")`
3. **KNOWN BUG**: trailing `Z` in input doesn't match format pattern → parse fails → returns null → assumes expired
4. If expired: remove from cache, return null → triggers fresh fetch

---

## Shutdown Flow (both connectors)

```
OSGi Stop Signal
     │
     ▼
BundleActivator.stop()
     │
     ▼
policyHandler.destroy()
     │  ├── catalog-sync: cache.clear() → clears both maps
     │  └── provider-fetch: super.destroy() only (no explicit cache clear)
     │
     ▼
policyHandler = null
```
