# Test Specifications — Invariant Verification

> **Back to**: [README](../README.md) · **Related**: [Business Invariants](../specialized/business-invariants.md) · [Validation Criteria](validation-criteria.md) · [Component Order](component-order.md)

---

## Test Suite Overview

Tests are organized by invariant ID. Each test verifies that the corresponding business rule is preserved after modernization.

---

## Cross-Connector Tests

### T-X-01: Cross-Layer Configuration Test (INV-X-01)
- **Purpose**: Verify that policy handler reads timeout (and other config) from WS-Policy XML at startup
- **Setup**: Provide WS-Policy XML with known values (e.g., timeout=5000ms)
- **Steps**:
  1. Construct `PolicyXmlReader` with test XML on classpath
  2. Call `readTimeoutMillis()`
  3. Assert returned value matches XML value (5000)
- **Variants**: Test with missing XML (should return default 30000), test with malformed XML (should return default)
- **Coverage**: Both catalog-sync and provider-fetch `PolicyXmlReader` classes

### T-X-02: Fault Mapping Consistency Test (INV-X-02)
- **Purpose**: Verify that success/failure mapping is consistent between XML declaration and Java implementation
- **Steps**:
  1. Create `CatalogResponse` with `responseCode = 0` → assert `isSuccess() == true`
  2. Create `CatalogResponse` with `responseCode = 1` → assert `isSuccess() == false`
  3. Verify XML declares `<lg:rule providerCode="0" outcome="success"/>`
- **Coverage**: `CatalogResponse.isSuccess()`, fault mapping in both policy XML files

---

## Catalog-Sync Tests

### T-CS-01: Two-Step Chained Call Test (INV-CS-01)
- **Purpose**: Verify that Step 1 (REST) produces a handle that Step 2 (SOAP) accepts
- **Setup**: Mock REST endpoint returning `{"handle":"test-handle-123","expires_in":3600}`; mock SOAP endpoint accepting handle in request
- **Steps**:
  1. Call `SessionHandleClient.fetchHandle()`
  2. Assert returned `SessionHandle.getHandle()` == "test-handle-123"
  3. Call `CatalogSoapClient.startCatalogSessionWithHandle("test-handle-123")`
  4. Assert SOAP request XML contains `<tns:handle>test-handle-123</tns:handle>`
- **Verify**: Handle is passed verbatim between steps (no modification)

### T-CS-02: responseCode Success Test (INV-CS-02)
- **Purpose**: Verify that only `responseCode == 0` is treated as success
- **Setup**: Mock SOAP response with `responseCode = 0` and `responseCode = 5`
- **Steps**:
  1. Parse response with `responseCode = 0` → assert `isSuccess() == true`
  2. Parse response with `responseCode = 5` → assert `isSuccess() == false`
  3. Assert field name in parsed XML is exactly `responseCode` (not `response_code`)

### T-CS-03: Required Field Names Test (INV-CS-03)
- **Purpose**: Verify exact field names are extracted from SOAP response
- **Setup**: Mock SOAP response with `handle`, `locale`, `newAlert` fields
- **Steps**:
  1. Parse response → assert `getHandle()` matches expected value
  2. Assert `getLocale()` matches expected value
  3. Assert `isNewAlert()` matches expected value
  4. Test with missing `handle` → assert handler throws exception "missing required fields"

### T-CS-04: Parent-Child Cache Cascade Test (INV-CS-04)
- **Purpose**: Verify that expired parent invalidates all child cursors
- **Setup**: Create `HandleCursorCache`, insert parent with short TTL (1ms), insert 3 child cursors
- **Steps**:
  1. Insert parent handle with `ttlMillis = 1`
  2. Insert 3 child cursors under same parent key
  3. Sleep briefly (>1ms) to ensure parent expires
  4. Call `getHandle(key)` → assert returns null (parent expired)
  5. Call `getCursor(key, cursorId)` for each child → assert all return null (cascade)
- **Additional**: Test that `invalidateChildrenOf()` also removes children
- **Constraint**: Verify `childTtlSeconds < parentTtlSeconds` is validated at init

### T-CS-05: Hand-Rolled Cache Correctness (INV-CS-05)
- **Purpose**: Verify cache operates correctly under concurrent access
- **Steps**:
  1. Run putHandle/getHandle from multiple threads simultaneously
  2. Assert no data corruption (handles not mixed up)
  3. Assert cascade still works correctly under concurrent access

---

## Provider-Fetch Tests

### T-PF-01: Dual Shape Test (INV-PF-01)
- **Purpose**: Verify both PUT and POST shapes produce valid requests and identical responses
- **Setup**: Mock provider endpoint accepting both PUT and POST
- **Steps**:
  1. Call `fetchViaPut(new FetchRequest("ACCT","REGION","BRAND"))` → capture request
  2. Assert URL contains `?account=ACCT&region=REGION&brandID=BRAND`
  3. Call `fetchViaPost(same request)` → capture request
  4. Assert body contains `{"account":"ACCT","region":"REGION","brandID":"BRAND"}`
  5. Assert both produce equivalent `FetchResponse`
- **Field names**: Verify `brandID` (not `brand_id` or `brandId`)

### T-PF-02: Quota Maximum Test (INV-PF-02)
- **Purpose**: Verify per-IP quota limit is enforced
- **Setup**: Create `IpBoundQuotaCache(3)` (limit 3 for testing)
- **Steps**:
  1. Call `tryAcquire("10.0.0.1")` 3 times → assert all return true
  2. Call `tryAcquire("10.0.0.1")` 4th time → assert returns false
  3. Call `tryAcquire("10.0.0.2")` → assert returns true (different IP)

### T-PF-03: Rolling Window Test (INV-PF-03)
- **Purpose**: Verify quota uses rolling window, not calendar-day reset
- **Setup**: Create `IpBoundQuotaCache(2)` (limit 2)
- **Steps**:
  1. Acquire slot at T=0
  2. Acquire slot at T=0 → 2 used, at limit
  3. Acquire at T=0 → should fail (at limit)
  4. Simulate 24h passage (or use injectable clock)
  5. Acquire again → should succeed (old timestamps pruned)
- **Verify**: Pruning removes timestamps older than 24h, not those from "yesterday"

### T-PF-04: ISO Timestamp Parsing Test (INV-PF-04)
- **Purpose**: Verify ISO-8601 parsing handles trailing Z correctly (post-fix)
- **Input**: `"2026-04-20T13:13:15.686Z"`
- **Steps**:
  1. Call `IsoExpiryParser.parseExpiryTimestamp("2026-04-20T13:13:15.686Z")`
  2. Assert result is NOT null (after fix — currently returns null due to bug)
  3. Assert parsed date matches expected UTC time
  4. Call `IsoExpiryParser.isExpired()` with future timestamp → assert false
  5. Call `IsoExpiryParser.isExpired()` with past timestamp → assert true
  6. Call `IsoExpiryParser.isExpired(null)` → assert true (fail-safe)

### T-PF-05: Jedis Reference Test (INV-PF-05)
- **Purpose**: Verify Jedis dependency is correctly handled (connected or removed)
- **Steps**:
  1. If Jedis removed: assert no `redis.clients.jedis` imports in compiled code
  2. If Jedis connected: assert `jedisPool` is initialized, `get()`/`setex()` work
  3. Assert `demonstrateJedisShape()` either removed or integrated

---

## Cross-Layer Configuration Tests

### T-XL-01: XML-Java Namespace Consistency
- **Purpose**: Verify namespace strings match between XML files and Java reader code
- **Steps**:
  1. Extract namespace from `catalog-sync.xml` → `http://acme.example.com/akana/policy/catalog`
  2. Assert `PolicyXmlReader` (catalog) uses the same namespace in `getElementsByTagNameNS()`
  3. Same for provider-fetch namespace: `http://acme.example.com/akana/policy/fetch`

### T-XL-02: Default Value Consistency
- **Purpose**: Verify Java defaults match XML values when XML is unavailable
- **Steps**: For each PolicyXmlReader method, assert default return matches the value declared in the corresponding XML file
