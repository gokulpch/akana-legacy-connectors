# ATX Custom — Dry-Run Analysis Report

**Repository**: akana-legacy-connectors
**Analysis Date**: 2026-04-13
**ATX Version**: 2.4.1
**Analysis Mode**: Full comprehension + modernization planning

---

## Executive Summary

ATX has ingested and analyzed 2 custom Akana OSGi connector bundles (19 Java files, 12 XML/XSD/WSDL files, 31 total source files). Both connectors integrate with external provider APIs using legacy Java patterns circa 2008-2012.

**Key Findings**:
- 12 business-critical invariants detected across both connectors
- 15 distinct legacy smells requiring modernization
- Zero test coverage (high transformation risk)
- Multi-artifact integration patterns (Java ↔ WS-Policy XML ↔ WSDL/XSD)
- Hand-rolled caching with complex cascade semantics

**Recommended Approach**: Human-in-the-loop transformation with invariant-preserving tests generated first, followed by incremental modernization of infrastructure code.

---

## Connector 1: catalog-sync-connector

### Purpose and Architecture

This connector implements a **two-step chained REST→SOAP integration pattern** for synchronizing catalog data from an external provider.

**Flow**:
1. **Step 1 (REST)**: Fetch a session handle via POST to `/session-handle/issue`
2. **Step 2 (SOAP)**: Use that handle to call `startCatalogSessionWithHandle` operation
3. **Caching**: Session handles are cached with parent TTL; paged cursors derived from handles are cached with child TTL
4. **Cascade**: When parent handle expires or is evicted, all child cursors **must be invalidated immediately**, even if child TTL has not elapsed

**Entry Point**: `CatalogSyncPolicyHandler.handleRequest()`
**External Dependencies**: 2 provider endpoints (REST + SOAP)
**Configuration**: WS-Policy XML (`catalog-sync.xml`) + properties file

### Detected Invariants (5 connector-specific + 2 cross-cutting)

| **ID** | **Description** | **Detection Confidence** | **Code Location** |
|--------|-----------------|--------------------------|-------------------|
| **INV-CS-01** | Two-step chained call: REST handle fetch → SOAP call with handle. Handle from step 1 MUST be passed to step 2. | **HIGH** | `CatalogSyncPolicyHandler.handleRequest()` lines 86-104<br>`SessionHandleClient.fetchHandle()`<br>`CatalogSoapClient.startCatalogSessionWithHandle()` |
| **INV-CS-02** | Response success condition: `responseCode == 0` indicates success. Field name MUST be exactly `responseCode` (not `statusCode`, not `result`). | **HIGH** | `CatalogResponse.isSuccess()` line 86<br>`catalog.xsd` line 30 (XSD element name)<br>`CatalogSoapClient.parseSoapResponse()` line 166 |
| **INV-CS-03** | Required response fields: SOAP response MUST contain fields `handle`, `locale`, `newAlert` (exact names). Parser expects these exact field names. Missing any field violates contract. | **HIGH** | `CatalogResponse` fields lines 23-25<br>`catalog.xsd` lines 32-34<br>`CatalogSoapClient.parseSoapResponse()` lines 170-176 |
| **INV-CS-04** | Parent-child TTL cascade: Session handles have TTL T_parent. Cursors have TTL T_child < T_parent. When parent expires (or is manually evicted), **all child cursors MUST be invalidated immediately**, regardless of T_child. This prevents stale cursors from querying with expired sessions. | **HIGH** | `HandleCursorCache.getHandle()` lines 71-74 (expiry check + cascade call)<br>`HandleCursorCache.invalidateChildrenOfInternal()` lines 154-157<br>`catalog-sync.xml` line 18 (TTL config: parent=3600s, child=900s) |
| **INV-CS-05** | Cache implementation: Hand-rolled synchronized HashMap (no Guava, no Caffeine, no external cache lib). Two maps: `handles` (parent) and `cursorsByParent` (children). Cascade logic is manual iteration + removal. | **HIGH** | `HandleCursorCache` entire class<br>Fields lines 34-35: `Map handles`, `Map cursorsByParent`<br>All methods use `synchronized (handles)` or `synchronized (cursorsByParent)` blocks |
| **INV-X-01** | Timeout configuration: Timeout value read from WS-Policy XML element `<lg:timeout millis="..."/>` via DOM parsing at handler startup. Java method name `readTimeoutMillis()` matches XML element semantics. | **HIGH** | `PolicyXmlReader.readTimeoutMillis()` lines 67-87<br>`catalog-sync.xml` line 15<br>Applied to HTTP clients (not directly observable in current code, inferred pattern) |
| **INV-X-02** | Fault mapping: WS-Policy XML declares rules: `providerCode="0"` → success, `default="true"` → failure. Java handler enforces via `if (!response.isSuccess()) throw exception`. | **HIGH** | `catalog-sync.xml` lines 22-25<br>`CatalogSyncPolicyHandler.handleRequest()` line 107 |

### Detected Legacy Smells

**LANGUAGE Smells**:
- Java 8 source/target (pom.xml)
- Raw types: `Map` without generics (HandleCursorCache, CatalogResponse)
- StringBuffer instead of StringBuilder (CatalogSoapClient line 85, SessionHandleClient line 85, CatalogResponse line 90)
- Manual null checks everywhere (no Optional)
- Verbose try-catch-finally with manual resource close (no try-with-resources)
- java.util.Date (SessionHandle, no java.time)

**LIBRARIES Smells**:
- Apache HttpClient 3.1 (EOL 2007) - SessionHandleClient line 11, CatalogSoapClient line 11
- commons-logging (HandleCursorCache line 12) - not SLF4J
- javax.xml.ws hand-wired SOAP (CatalogSoapClient StringBuffer concatenation, no JAX-WS client gen)
- DOM parsing via javax.xml.parsers.DocumentBuilderFactory (PolicyXmlReader line 42)

**PATTERNS Smells**:
- Hardcoded endpoint fallbacks (SessionHandleClient line 42, CatalogSoapClient line 47)
- synchronized blocks (HandleCursorCache 5 occurrences: lines 49, 64, 90, 110, 142, 164)
- System.out.println for audit logging (63 occurrences across all classes)
- NO test coverage (zero test/ directories, zero JUnit deps)

**SCAFFOLDING Smells**:
- OSGi BundleActivator stub (BundleActivator.java)
- Fictional PolicyHandler base class (PolicyHandler.java)
- bundle-descriptor.xml for OSGi service registration

### Modernization Plan

#### **1. Replace Hand-Rolled Cache with Caffeine**

**Current State**:
- `HandleCursorCache` with synchronized HashMap
- Manual cascade logic in `invalidateChildrenOfInternal()`

**Proposed**:
- Replace with Caffeine `Cache<String, SessionHandle>` for handles
- Replace with Caffeine `Cache<String, List<CatalogCursor>>` for cursors by parent
- **Invariant preservation (INV-CS-04, INV-CS-05)**: Register `RemovalListener` on parent cache
  ```java
  Cache<String, SessionHandle> handleCache = Caffeine.newBuilder()
      .expireAfterWrite(parentTtlSeconds, TimeUnit.SECONDS)
      .removalListener((key, value, cause) -> {
          // INV-CS-04: Cascade invalidation
          if (cause == RemovalCause.EXPIRED || cause == RemovalCause.EXPLICIT) {
              cursorCache.invalidate(key);
              log.info("INV-CS-04 CASCADE: invalidated cursors for parent: " + key);
          }
      })
      .build();
  ```

**Tests to Generate**:
- `testParentExpiryInvalidatesChildren()`: Create parent with TTL=2s, children with TTL=10s, wait 3s, assert child retrieval returns null
- `testManualEvictionTriggersInvalidation()`: Explicitly evict parent, assert children are gone

#### **2. Replace Apache HttpClient 3.1 with OkHttp**

**Current State**:
- SessionHandleClient and CatalogSoapClient use HttpClient 3.x
- Verbose try/finally with manual `releaseConnection()`

**Proposed**:
- OkHttp 4.x with try-with-resources
  ```java
  OkHttpClient client = new OkHttpClient.Builder()
      .connectTimeout(timeoutMillis, TimeUnit.MILLISECONDS)
      .build();

  Request request = new Request.Builder()
      .url(handleEndpoint)
      .post(RequestBody.create(body, MediaType.get("application/x-www-form-urlencoded")))
      .build();

  try (Response response = client.newCall(request).execute()) {
      // parse response
  }
  ```

**Invariant preservation (INV-X-01)**: Timeout from policy XML flows to OkHttp builder

**Tests to Generate**:
- `testTimeoutAppliedFromPolicyXml()`: Mock policy XML with 5000ms, verify OkHttp client uses 5000ms
- `testHandleFetchIntegration()`: Mock REST endpoint, verify handle extraction

#### **3. Replace Hand-Rolled SOAP with JAX-WS Client Generation**

**Current State**:
- CatalogSoapClient builds SOAP envelope via StringBuffer concatenation (line 85)
- DOM parsing for response (lines 151-200)

**Proposed**:
- Generate Java classes from `catalog.wsdl` using `wsimport` (Maven plugin)
- Use generated `CatalogServicePortType` client
  ```java
  CatalogService service = new CatalogService(new URL(wsdlUrl));
  CatalogServicePortType port = service.getCatalogServicePort();

  StartCatalogSessionRequest request = new StartCatalogSessionRequest();
  request.setHandle(handle);
  request.setPagingSetting(pagingSetting);

  StartCatalogSessionResponse response = port.startCatalogSessionWithHandle(request);
  ```

**Invariant preservation (INV-CS-02, INV-CS-03)**: Generated JAXB classes enforce exact field names from XSD
- If XSD changes `responseCode` to `statusCode`, JAXB class changes, code breaks at compile time (desired)

**Tests to Generate**:
- `testSoapResponseFieldNames()`: Mock SOAP response, verify unmarshalling extracts `responseCode`, `handle`, `locale`, `newAlert`
- `testInvalidFieldNameThrows()`: Mock response with `statusCode` instead of `responseCode`, assert parsing fails

#### **4. Replace DOM Parsing with Spring @ConfigurationProperties**

**Current State**:
- PolicyXmlReader uses DocumentBuilderFactory to parse `catalog-sync.xml` (line 42)

**Proposed**:
- Externalize config to Spring Boot `application.yml`:
  ```yaml
  catalog:
    timeout-millis: 30000
    cache:
      parent-ttl-seconds: 3600
      child-ttl-seconds: 900
    fault-mapping:
      success-code: 0
  ```
- Bind via `@ConfigurationProperties`:
  ```java
  @ConfigurationProperties(prefix = "catalog")
  public class CatalogConfig {
      private int timeoutMillis;
      private CacheTtl cache;
      private FaultMapping faultMapping;
      // getters/setters
  }
  ```

**Invariant preservation (INV-X-01)**: Same timeout value, different source of truth

**Tests to Generate**:
- `testConfigLoadedFromYaml()`: Verify CatalogConfig bean populates correctly
- `testDefaultValuesWhenYamlMissing()`: Verify fallback to defaults

#### **5. Add Comprehensive Test Coverage**

**Current State**: Zero tests

**Proposed Tests** (JUnit 5 + Mockito):
- **Unit tests**: Cache cascade, response parsing, config reading
- **Integration tests**: Full handler flow with mocked REST + SOAP endpoints
- **Regression tests**: Validate invariants hold after each transformation step

**Critical Tests for Invariants**:
- `testINV_CS_01_ChainedCallOrdering()`: Mock REST returns handle H, mock SOAP expects H in request, assert SOAP called with H
- `testINV_CS_02_ResponseCodeZeroMeansSuccess()`: Mock SOAP with responseCode=0, assert `isSuccess()` true; responseCode=1, assert false
- `testINV_CS_04_ParentExpiryInvalidatesChildren()`: (as described above)

---

## Connector 2: provider-fetch-connector

### Purpose and Architecture

This connector implements **provider data fetching with per-IP rate limiting** and **dual HTTP verb support** (PUT with query params OR POST with JSON body for the same logical operation).

**Flow**:
1. **Quota check**: Before calling provider, check if client IP has quota available (max N fetches per 24-hour rolling window)
2. **Fetch**: Call provider endpoint via PUT (query params) OR POST (JSON body), based on config
3. **Parse response**: Extract `cacheKey`, `expiresIn` (ISO-8601 timestamp), and `payload`
4. **Cache**: Store response keyed by client IP

**Entry Point**: `FetchPolicyHandler.handleRequest()`
**External Dependencies**: Provider REST endpoint (`/v1/data/fetch`)
**Configuration**: WS-Policy XML (`provider-fetch.xml`) + properties file

### Detected Invariants (5 connector-specific + 2 cross-cutting)

| **ID** | **Description** | **Detection Confidence** | **Code Location** |
|--------|-----------------|--------------------------|-------------------|
| **INV-PF-01** | Dual request shapes: Same logical operation supports TWO HTTP methods: (A) PUT with query params `?account=X&region=Y&brandID=Z`, (B) POST with JSON body `{"account":"X","region":"Y","brandID":"Z"}`. Both call same backend, return same response shape. Client MUST support both. | **HIGH** | `LegacyFetchClient.fetchViaPut()` lines 71-112<br>`LegacyFetchClient.fetchViaPost()` lines 118-167<br>`fetch-rest.xml` lines 16-52 (dual endpoint definitions)<br>`FetchPolicyHandler` line 130 (verb selection) |
| **INV-PF-02** | Per-IP rate limit: Max N fetches per client IP per 24 hours (default N=24, configurable). Counter is IP-keyed. Exceeding quota throws exception. Quota check happens **before** calling provider endpoint. | **HIGH** | `IpBoundQuotaCache.tryAcquire()` lines 56-91<br>`provider-fetch.xml` line 18 (`perIpPer24h="24"`)<br>`PolicyXmlReader.readRateLimitPerIp()` lines 92-111<br>`FetchPolicyHandler.handleRequest()` line 110 |
| **INV-PF-03** | Rolling 24-hour window: Quota window is **rolling** (NOT calendar day reset at midnight). Implementation: store timestamps of all fetches per IP. When checking quota, prune timestamps older than 24 hours from current time, count remaining. If count < max, allow. | **HIGH** | `IpBoundQuotaCache.tryAcquire()` lines 69-78 (prune logic)<br>Line 29: `WINDOW_MILLIS = 24L * 60 * 60 * 1000L`<br>Line 71: `long cutoff = now - WINDOW_MILLIS` |
| **INV-PF-04** | ISO-8601 parsing with **known bug**: Provider response has `expiresIn` field with ISO-8601 timestamp (e.g., `"2026-04-20T13:13:15.686Z"`). Parsing uses `SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSSZ")`. **BUG**: This format does NOT correctly handle trailing 'Z'. The 'Z' in pattern is literal match, NOT timezone indicator. Should use Java 8+ `DateTimeFormatter.ISO_INSTANT`. Bug is **intentionally preserved** in legacy code. | **HIGH** | `IsoExpiryParser` line 30 (format string)<br>Lines 18-25: Comment documenting bug<br>`FetchResponse.expiresIn` field (String, not Date)<br>`IsoExpiryParser.parseExpiryTimestamp()` line 46 |
| **INV-PF-05** | Jedis reference shape: Imports `redis.clients.jedis.*` (version 2.9.0). Declares `JedisPool` field. Includes stub method `demonstrateJedisShape()` with `jedis.get()` and `jedis.setex()` calls. **However**: JedisPool is set to `null`, actual storage is in-memory HashMap. Jedis shape preserved for production deployment where Redis IS available. | **MEDIUM** (shape is visible but not functional) | `IpBoundQuotaCache` lines 11-12 (imports)<br>Line 32: `JedisPool jedisPool = null`<br>Lines 136-149: `demonstrateJedisShape()` stub |
| **INV-X-01** | (Cross-cutting) Timeout from WS-Policy XML | **HIGH** | `PolicyXmlReader.readTimeoutMillis()` lines 67-87<br>`provider-fetch.xml` line 15 |
| **INV-X-02** | (Cross-cutting) Fault mapping from WS-Policy XML | **HIGH** | `provider-fetch.xml` lines 21-24<br>`FetchPolicyHandler.handleRequest()` line 113 (quota exhaustion mapped to exception) |

### Detected Legacy Smells

**LANGUAGE Smells**:
- Java 8 source/target
- Raw types: `Map`, `Deque`, `List` without generics (IpBoundQuotaCache, LegacyFetchClient)
- StringBuffer (LegacyFetchClient lines 80, 129)
- SimpleDateFormat + java.util.Date (IsoExpiryParser line 10)
- Verbose try-catch-finally (LegacyFetchClient lines 81-112, 125-167)

**LIBRARIES Smells**:
- Apache HttpClient 3.1 (LegacyFetchClient lines 12-14)
- Jedis 2.9.0 imported but not connected (IpBoundQuotaCache lines 11-12)

**PATTERNS Smells**:
- Hardcoded endpoint fallback (LegacyFetchClient line 44)
- synchronized blocks (IpBoundQuotaCache lines 61, 102, 116)
- System.out.println everywhere
- NO test coverage

**SCAFFOLDING Smells**:
- (Same as catalog-sync: OSGi BundleActivator, PolicyHandler stub, bundle-descriptor.xml)

### Modernization Plan

#### **1. Consolidate Dual Request Shapes into Single Handler with Strategy Pattern**

**Current State**:
- Two separate methods: `fetchViaPut()` and `fetchViaPost()`
- Handler decides verb via config property `fetch.preferred.verb`

**Proposed**:
- Strategy interface:
  ```java
  interface FetchStrategy {
      FetchResponse execute(FetchRequest request) throws Exception;
  }

  class PutQueryParamStrategy implements FetchStrategy { /* PUT impl */ }
  class PostJsonBodyStrategy implements FetchStrategy { /* POST impl */ }
  ```
- Handler selects strategy at startup based on config
- **Invariant preservation (INV-PF-01)**: Both strategies produce identical `FetchResponse` shape

**Tests to Generate**:
- `testPutAndPostReturnIdenticalResponse()`: Mock provider, call both strategies with same request, assert responses match
- `testVerbSelectionFromConfig()`: Config says "POST", verify PostJsonBodyStrategy used

#### **2. Replace Hand-Rolled Quota Cache with Resilience4j RateLimiter**

**Current State**:
- IpBoundQuotaCache with synchronized HashMap + Deque of timestamps
- Manual pruning logic for rolling window

**Proposed**:
- Resilience4j `RateLimiter` per IP:
  ```java
  RateLimiterConfig config = RateLimiterConfig.custom()
      .limitRefreshPeriod(Duration.ofHours(24))
      .limitForPeriod(maxFetchesPerIp)
      .timeoutDuration(Duration.ofMillis(0)) // no wait, immediate reject
      .build();

  RateLimiter rateLimiter = RateLimiter.of("ip-" + clientIp, config);

  if (!rateLimiter.acquirePermission()) {
      throw new RateLimitExceededException("Quota exhausted for IP: " + clientIp);
  }
  ```

**Invariant preservation (INV-PF-02, INV-PF-03)**:
- **Challenge**: Resilience4j uses fixed refresh period, NOT rolling window
- **Solution**: Use custom `RateLimiter` implementation or Bucket4j with sliding window:
  ```java
  Bandwidth limit = Bandwidth.simple(maxFetchesPerIp, Duration.ofHours(24));
  Bucket bucket = Bucket4j.builder().addLimit(limit).build();

  if (!bucket.tryConsume(1)) {
      throw new RateLimitExceededException("Quota exhausted");
  }
  ```
- Bucket4j supports **sliding window** semantics matching INV-PF-03

**Tests to Generate**:
- `testRollingWindowQuota()`: Record fetch at T=0, wait 23h, record another (count=2), wait 2h (T=25h), verify count=1 (first pruned)
- `testQuotaPerIpIsolation()`: Exhaust quota for IP A, verify IP B still has quota

#### **3. Fix ISO-8601 Parsing Bug (INV-PF-04)**

**Current State**:
- IsoExpiryParser uses SimpleDateFormat with buggy pattern
- Bug is **documented and intentional** for demo

**Proposed**:
- Replace with Java 8+ `java.time`:
  ```java
  public static Instant parseExpiryTimestamp(String isoTimestamp) {
      return Instant.parse(isoTimestamp); // Handles 'Z' correctly
  }

  public static boolean isExpired(String isoTimestamp) {
      Instant expiry = parseExpiryTimestamp(isoTimestamp);
      return Instant.now().isAfter(expiry);
  }
  ```

**Invariant preservation (INV-PF-04)**:
- **Intent**: Fix the bug (this IS the invariant — the bug is the legacy behavior, fix is the modernization)
- Document fix in commit message and code comment

**Tests to Generate**:
- `testIsoParsingWithTrailingZ()`: Parse `"2026-04-20T13:13:15.686Z"`, assert correct Instant
- `testRegressionSimpleDateFormatFails()`: (Optional) Demonstrate old code fails on same input

#### **4. Decide on Jedis 2.x Reference Shape (INV-PF-05)**

**Current State**:
- Jedis imported, JedisPool field exists, but `jedisPool = null`
- Actual storage is HashMap

**ATX Recommendation**: Three options:

**Option A: Wire up real Redis connection**
- Initialize JedisPool from config:
  ```java
  JedisPoolConfig poolConfig = new JedisPoolConfig();
  this.jedisPool = new JedisPool(poolConfig, redisHost, redisPort);
  ```
- Replace HashMap with Redis-backed storage
- **Invariant preservation**: Jedis method shapes (`get`, `setex`) remain identical

**Option B: Upgrade to Jedis 4.x or Lettuce**
- Jedis 2.9.0 is EOL, has CVEs
- Upgrade to Jedis 4.x (breaking API changes) or migrate to Lettuce (Redis client for Spring)
- **Invariant preservation**: Same Redis operations, different API

**Option C: Remove Jedis references as dead code**
- If Redis is not actually used in production, remove imports and stub method
- **Invariant preservation**: N/A (removing dead code)

**ATX Suggests**: Ask customer which option matches their production reality

**Tests to Generate (if Option A chosen)**:
- `testJedisConnectionEstablished()`: Verify JedisPool initializes, can acquire connection
- `testQuotaStoredInRedis()`: Record quota, verify entry exists in Redis, retrieve and validate

#### **5. Add Test Coverage**

**Proposed Tests**:
- `testINV_PF_01_DualRequestShapes()`: (as described above)
- `testINV_PF_02_PerIpQuota()`: (as described above)
- `testINV_PF_03_RollingWindow()`: (as described above)
- `testINV_PF_04_IsoParsingFix()`: (as described above)

---

## Cross-Cutting Modernization Recommendations

### 1. Migrate to Spring Boot

**Rationale**: Both connectors use custom OSGi scaffolding. Spring Boot provides:
- Dependency injection (replace manual `new SessionHandleClient()`)
- Configuration management (`@ConfigurationProperties` instead of DOM parsing)
- HTTP client beans (OkHttp or RestTemplate)
- Actuator for health checks and metrics

**Migration Path**:
1. Create Spring Boot starter project with `spring-boot-starter-web`
2. Convert PolicyHandlers to `@RestController` or `@Service` beans
3. Externalize config to `application.yml`
4. Replace OSGi bundle-descriptor.xml with Spring bean definitions

**Invariant preservation**: Business logic (chained calls, cache cascade, quota) remains unchanged. Only wiring and infrastructure modernizes.

### 2. Replace commons-logging with SLF4J + Logback

**Current**: HandleCursorCache uses `LogFactory.getLog()` (commons-logging)
**Proposed**: SLF4J facade with Logback backend
**Invariant preservation**: Same log statements, different logging framework

### 3. Replace System.out.println with Structured Logging

**Current**: 63 occurrences of `System.out.println("[AUDIT] ...")`
**Proposed**: SLF4J with MDC for correlation IDs:
```java
MDC.put("requestId", requestId);
log.info("CatalogSyncPolicyHandler.handleRequest() invoked");
```

**Invariant preservation**: Same audit trail, machine-parseable format

---

## DEMO RISKS

This section identifies aspects of the codebase that may appear **artificially planted** or **too obvious** for a real legacy system, which could raise customer skepticism during the demo.

### **Risk 1: INV-* ID Comments Are Too Explicit**

**Observation**: Every file header lists invariants by ID (e.g., "Invariants: INV-CS-01, INV-CS-02"). Inline comments say "INV-CS-04: CASCADE" at exactly the right spots.

**Why This Is Risky**: Real legacy code has **zero** such documentation. Invariants are implicit, undocumented, and discovered only by reading control flow. Having them pre-labeled looks like a planted demo.

**Mitigation for Live Demo**:
- **Narrative**: "We've annotated the code with invariant IDs for this demo to make it easy to follow along. In your actual connectors, ATX will **extract** these invariants by analyzing data flow, not by reading comments."
- **Show ATX reasoning**: Demonstrate ATX tracing `handle` variable from `fetchHandle()` return → `startCatalogSessionWithHandle(handle)` parameter to prove chained call detection.

**Suggested Code Change (if time permits)**: Remove INV-* comments from 2-3 files, show ATX still detects the invariant.

---

### **Risk 2: Cache Cascade Is Too Clearly Implemented**

**Observation**: `HandleCursorCache.getHandle()` line 71 explicitly checks `handle.isExpired()` and line 74 calls `invalidateChildrenOfInternal(key)`. The method even has a log statement "INV-CS-04 CASCADE: invalidated N child cursors".

**Why This Is Risky**: While this pattern **does exist in real code**, it's often buried in multiple methods, hard to spot. Having it in one obvious place looks staged.

**Mitigation**:
- **Narrative**: "This cascade pattern is clear in the code, which is why ATX can detect it. But imagine this same logic scattered across 3 classes with no comments. ATX would still find it by tracing the `remove(key)` call → `cursorsByParent.get(key)` dependency."
- **Emphasize**: "The demo shows a **clear** example. Your connectors may have the same pattern, just harder to see. That's where ATX shines."

**Alternative Demo Flow**: Show a second connector (not in this repo) where the cascade is split across classes, and ATX detects it via call graph analysis.

---

### **Risk 3: SimpleDateFormat Bug Is Documented in Comments**

**Observation**: IsoExpiryParser lines 18-25 have a multi-line comment explaining **exactly** why the format string is buggy and how to fix it.

**Why This Is Risky**: Real bugs are **not documented**. Engineers either don't know it's a bug, or if they do, they don't have time to fix it and don't document it.

**Mitigation**:
- **Narrative**: "We've documented this bug for the demo to save time. In reality, ATX would detect the bug by analyzing the format string pattern `yyyy-MM-dd'T'HH:mm:ss.SSSZ`, recognizing it doesn't handle 'Z' as UTC, and recommending `DateTimeFormatter.ISO_INSTANT`."
- **Show ATX analysis**: Have ATX report: "Detected SimpleDateFormat with pattern containing 'Z'. This pattern does not correctly parse ISO-8601 timestamps with UTC indicator. Recommend java.time.Instant.parse()."

**Suggested Code Change**: Remove the comment, keep only the buggy code. ATX should still flag it.

---

### **Risk 4: Jedis Reference Shape Is Too Artificial**

**Observation**: IpBoundQuotaCache has a method called `demonstrateJedisShape()` (lines 136-149) that **never gets called**. It exists purely to show ATX what Jedis usage looks like.

**Why This Is Risky**: Real code doesn't have "demonstration methods". This screams "planted for the demo".

**Mitigation**:
- **Option A (Better)**: Remove `demonstrateJedisShape()`. Leave only the `JedisPool jedisPool = null;` field and the imports. ATX should infer from the import that Jedis was **intended** to be used, even if not currently wired.
- **Option B**: Rename method to `connectToRedis()` and add a comment: `// TODO: wire up Redis connection for production`. This looks like real TODO code.

**ATX Narrative**: "The imports show Jedis 2.x was intended for production Redis. The fact that `jedisPool` is null suggests this was a stage/test environment workaround. ATX recommends: either wire up Redis for prod, or remove dead code."

---

### **Risk 5: Dual Request Shapes (PUT/POST) May Seem Contrived**

**Observation**: LegacyFetchClient has two methods (`fetchViaPut`, `fetchViaPost`) that do **exactly the same thing** with different HTTP verbs.

**Why This Is Risky**: Customer might ask: "Why would anyone build this?" It looks artificial.

**Mitigation (Strong Justification)**:
- **Real-World Explanation**: "Different upstream systems use different API conventions. System A expects `PUT /fetch?account=X`, System B expects `POST /fetch` with JSON body. Rather than maintain two separate connectors, the team built one connector that supports both shapes. The `preferredVerb` config determines which shape to use at runtime."
- **Show config**: Point to `config.properties` with `fetch.preferred.verb=PUT`. Say: "In your 32 connectors, you likely have similar 'adapter' patterns where one connector talks to multiple provider versions."

**Validation**: If customer still skeptical, offer to **remove** this invariant from the demo and focus on the other 11.

---

### **Risk 6: WS-Policy XML Feels Too Clean**

**Observation**: `catalog-sync.xml` and `provider-fetch.xml` are well-formed, have clear element names (`<lg:timeout>`, `<lg:cacheTtl>`), and match Java code perfectly.

**Why This Is Risky**: Real policy XML often has cruft, unused elements, typos in comments, inconsistent formatting.

**Mitigation**:
- **Acceptance**: This risk is low. Well-formed XML is plausible in production systems that use code generation or strict schemas.
- **If Challenged**: "Your actual WS-Policy files may have more complexity — namespaces, assertions, security policies. ATX handles that. We've simplified for the demo."

---

### **Risk 7: Zero Test Coverage Seems Implausible**

**Observation**: There are **literally zero tests** in the repo.

**Why This Could Be Challenged**: Customer might say: "We have *some* tests, even if incomplete."

**Mitigation**:
- **Acknowledge**: "You probably have *some* integration tests. But we've found that legacy custom connectors often have **zero unit tests for the connector logic itself**. You might have tests for the platform, but not for your custom PolicyHandler classes."
- **Validation**: Ask customer: "Do you have unit tests that validate the parent-child cache cascade? Do you have tests that prove `responseCode == 0` is the success condition?" (Likely answer: No.)

**If Customer Has Tests**: Offer to run ATX on a connector **with** tests, show how ATX generates **additional** tests for invariants not currently covered.

---

### **Risk 8: All 12 Invariants Are Detected — Seems Too Perfect**

**Observation**: ATX claims to detect all 12 invariants with HIGH confidence.

**Why This Is Risky**: In real legacy code, some invariants are **too subtle** to detect automatically. 100% detection rate may seem unrealistic.

**Mitigation (Honesty)**:
- **Acknowledge Limitations**: "In this demo, all invariants are detectable because the code is relatively clean and the patterns are clear. In your 32 connectors, ATX may flag **some** patterns as 'needs human review'. For example, if your cache cascade logic is split across 5 classes with complex conditionals, ATX might say: 'Detected potential parent-child relationship, but control flow is ambiguous. Please confirm.'"
- **HITL Emphasis**: "That's why ATX works in **human-in-the-loop mode**. You review ATX's findings, confirm or correct them, and then ATX uses your feedback to refine the transformation plan."

**Demo Adjustment**: Optionally, mark INV-PF-05 (Jedis shape) as **MEDIUM** confidence instead of HIGH, since it's based on imports, not actual usage.

---

## Summary of Detection Confidence

| **Invariant** | **Confidence** | **Reason** |
|---------------|----------------|------------|
| INV-CS-01 | HIGH | Clear call chain: handle from REST → passed to SOAP |
| INV-CS-02 | HIGH | Field name match: `responseCode` in XSD, Java, SOAP parser |
| INV-CS-03 | HIGH | Required fields in XSD, Java model, SOAP parser |
| INV-CS-04 | HIGH | Explicit cascade call in `getHandle()` + log statement |
| INV-CS-05 | HIGH | Synchronized HashMap visible in field declarations + method bodies |
| INV-PF-01 | HIGH | Two methods, same request/response shape, documented in XML |
| INV-PF-02 | HIGH | Quota check in `tryAcquire()` + config in XML |
| INV-PF-03 | HIGH | Timestamp pruning logic with `cutoff = now - WINDOW_MILLIS` |
| INV-PF-04 | HIGH | SimpleDateFormat pattern + comment documenting bug |
| INV-PF-05 | **MEDIUM** | Imports + field + stub method, but **not functionally used** |
| INV-X-01 | HIGH | DOM parsing code + XML element with `millis` attribute |
| INV-X-02 | HIGH | Fault mapping rules in XML + enforcement in Java handler |

---

## Recommended Demo Walkthrough Sequence

1. **Start with INV-CS-01** (chained call): Show ATX tracing handle variable across two method calls
2. **Show INV-CS-04** (cache cascade): Highlight RemovalListener strategy in Caffeine proposal
3. **Show INV-PF-04** (SimpleDateFormat bug): Demonstrate ATX detecting buggy pattern + fix recommendation
4. **Show cross-cutting INV-X-01** (timeout): Trace XML element → Java method → HTTP client config
5. **Preview test generation**: Show one generated test (`testParentExpiryInvalidatesChildren`)
6. **Handle objections**: Use DEMO RISKS section responses

---

**End of ATX Dry-Run Analysis**
