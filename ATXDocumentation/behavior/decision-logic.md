> ⚠️ **Early Access**: Behavior documentation is in early access. Please review critically.

# Decision Logic — All Decision Points in Application Code

> **Back to**: [README](../README.md) · **Related**: [Business Logic](business-logic.md) · [Workflows](workflows.md) · [Error Handling](error-handling.md)

---

## catalog-sync-connector

### D-CS-01: Cache Hit / Miss (SessionHandle)
- **Location**: `CatalogSyncPolicyHandler.handleRequest()` line ~80
- **Condition**: `cache.getHandle(cacheKey) == null`
- **True (MISS)**: Fetch new handle via `handleClient.fetchHandle()`
- **False (HIT)**: Reuse cached `SessionHandle`

### D-CS-02: Parent Handle Expiry (Cascade Trigger)
- **Location**: `HandleCursorCache.getHandle()` line ~63
- **Condition**: `handle.isExpired()` → `(now - issuedAtMillis) > ttlMillis`
- **True (EXPIRED)**: Remove parent, cascade-invalidate all children, return null
- **False (VALID)**: Return cached handle

### D-CS-03: SOAP Response Success Check
- **Location**: `CatalogSyncPolicyHandler.handleRequest()` line ~96
- **Condition**: `!catalogResponse.isSuccess()` → `responseCode != 0`
- **True (FAILURE)**: Log audit, throw exception with fault code (INV-X-02)
- **False (SUCCESS)**: Continue processing

### D-CS-04: Required Fields Present
- **Location**: `CatalogSyncPolicyHandler.handleRequest()` line ~102
- **Condition**: `catalogResponse.getHandle() == null || catalogResponse.getLocale() == null`
- **True (MISSING)**: Throw exception "Response missing required fields"
- **False (PRESENT)**: Continue processing

### D-CS-05: Cursor Present in Response
- **Location**: `CatalogSyncPolicyHandler.handleRequest()` line ~107
- **Condition**: `catalogResponse.getCursor() != null`
- **True**: Create `CatalogCursor` with child TTL, store in cache
- **False**: Skip cursor caching

### D-CS-06: Handle Fetch Result Null
- **Location**: `CatalogSyncPolicyHandler.handleRequest()` line ~86
- **Condition**: `handle == null` (after `fetchHandle()`)
- **True**: Throw exception "Failed to fetch session handle"
- **False**: Set TTL, store in cache

### D-CS-07: Child Cursor Expiry
- **Location**: `HandleCursorCache.getCursor()` line ~103
- **Condition**: `cursor.isExpired()`
- **True**: Remove cursor from list via iterator, return null
- **False**: Return valid cursor

### D-CS-08: HTTP Status Check (REST Handle Fetch)
- **Location**: `SessionHandleClient.fetchHandle()` line ~79
- **Condition**: `statusCode != 200`
- **True**: Throw exception "Handle fetch failed with status: X"
- **False**: Parse response body

### D-CS-09: HTTP Status Check (SOAP Catalog Call)
- **Location**: `CatalogSoapClient.startCatalogSessionWithHandle()` line ~83
- **Condition**: `statusCode != 200`
- **True**: Throw exception "SOAP call failed with status: X"
- **False**: Parse SOAP response

### D-CS-10: Policy XML Document Load
- **Location**: `PolicyXmlReader.loadPolicyDocument()`
- **Condition**: `is == null` (resource not found)
- **True**: Log warning, `policyDoc` remains null → all reads return defaults
- **False**: Parse XML into DOM `Document`

### D-CS-11: Config Properties Load
- **Location**: `SessionHandleClient.loadConfiguration()`, `CatalogSoapClient.loadConfiguration()`
- **Condition**: `is == null` (config.properties not found)
- **True**: Use hardcoded default endpoints
- **False**: Load from properties file

---

## provider-fetch-connector

### D-PF-01: IP Quota Available / Exhausted
- **Location**: `FetchPolicyHandler.handleRequest()` line ~91
- **Condition**: `!quotaCache.tryAcquire(clientIp)`
- **True (EXHAUSTED)**: Throw exception "Rate limit exceeded for IP" (INV-X-02)
- **False (AVAILABLE)**: Continue with fetch

### D-PF-02: Rolling Window Prune
- **Location**: `IpBoundQuotaCache.tryAcquire()` line ~69
- **Condition**: `timestamp.longValue() < cutoff` (where `cutoff = now - 24h`)
- **True**: Remove timestamp from deque (INV-PF-03 rolling window)
- **False**: Keep timestamp

### D-PF-03: Quota Count Check
- **Location**: `IpBoundQuotaCache.tryAcquire()` line ~78
- **Condition**: `timestamps.size() >= maxFetchesPerIp`
- **True**: Return false (quota exhausted)
- **False**: Add current timestamp, return true (slot acquired)

### D-PF-04: Response Cache Hit
- **Location**: `FetchPolicyHandler.handleRequest()` line ~97
- **Condition**: `cachedResponse != null` (from `quotaCache.get()`)
- **True**: Return early with cached response
- **False**: Proceed to external fetch

### D-PF-05: Cached Response Expiry (ISO Timestamp)
- **Location**: `IpBoundQuotaCache.get()` line ~107
- **Condition**: `IsoExpiryParser.isExpired(response.getExpiresIn())`
- **True (EXPIRED)**: Remove from cache, return null → triggers fresh fetch
- **False (VALID)**: Return cached response

### D-PF-06: PUT vs POST Selection
- **Location**: `FetchPolicyHandler.handleRequest()` line ~107
- **Condition**: `"POST".equalsIgnoreCase(preferredVerb)`
- **True**: Call `fetchClient.fetchViaPost(fetchRequest)` (Shape B)
- **False**: Call `fetchClient.fetchViaPut(fetchRequest)` (Shape A, default)

### D-PF-07: ISO Timestamp Parse Failure
- **Location**: `IsoExpiryParser.parseExpiryTimestamp()` line ~42
- **Condition**: `SimpleDateFormat.parse()` throws exception
- **True**: Log error, return null → caller assumes expired (fail-safe)
- **False**: Return parsed `Date`

### D-PF-08: ISO Timestamp Null / Empty
- **Location**: `IsoExpiryParser.parseExpiryTimestamp()` line ~34
- **Condition**: `isoTimestamp == null || isoTimestamp.length() == 0`
- **True**: Return null → caller assumes expired
- **False**: Attempt parse

### D-PF-09: HTTP Status Check (PUT/POST)
- **Location**: `LegacyFetchClient.fetchViaPut()` / `fetchViaPost()`
- **Condition**: `statusCode != 200`
- **True**: Throw exception "Fetch failed with status: X"
- **False**: Parse response body

### D-PF-10: Policy XML / Config Load
- **Location**: `PolicyXmlReader.loadPolicyDocument()`, `LegacyFetchClient.loadConfiguration()`, `FetchPolicyHandler.loadPreferredVerb()`
- **Condition**: Resource stream null or load exception
- **True**: Use hardcoded defaults
- **False**: Use loaded configuration
