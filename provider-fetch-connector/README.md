# Provider Fetch Connector

**🚨 NOT FOR PRODUCTION — Synthetic Demo Asset for AWS Transform Custom (ATX) Showcase 🚨**

---

## Purpose

This OSGi bundle is a **mock Akana custom connector** built exclusively for a live ATX sales demo with a customer. It mimics the structural patterns, technical debt, and artifact shape of a production Akana API gateway platform while containing **no real authentication code** and **no production business logic**.

The connector implements **dual coexisting request shapes (PUT + POST)** with **IP-bound rolling-window rate limiting** and **intentional ISO-8601 parsing bugs** to demonstrate ATX's ability to comprehend complex legacy integration patterns and modernize them in real-time.

---

## Provenance

This connector is a **re-skin of Production Example 2**, originally an IP-bound rate-limited OAuth token cache. The authentication verbs have been replaced with provider data fetch verbs:

- **Original**: OAuth token fetch with per-IP quota → dual request shapes (PUT query params / POST JSON body) → ISO timestamp expiry with SimpleDateFormat bug → Jedis 2.x cache reference
- **Re-skinned**: Provider data fetch with per-IP quota → dual request shapes (PUT query params / POST JSON body) → ISO timestamp expiry with SimpleDateFormat bug → Jedis 2.x cache reference (not connected)

The structural patterns, rate limiting behavior, timestamp parsing bug, and technical debt transfer verbatim from the original example.

---

## Architecture

### Class Diagram

```mermaid
classDiagram
    class BundleActivator {
        +start(BundleContext)
        +stop(BundleContext)
    }

    class FetchPolicyHandler {
        -PolicyXmlReader policyReader
        -IpBoundQuotaCache quotaCache
        -LegacyFetchClient fetchClient
        -String preferredVerb
        +init()
        +handleRequest(Object, Object)
        +destroy()
    }

    class PolicyXmlReader {
        -Document policyDoc
        +readTimeoutMillis() int
        +readRateLimitPerIp() int
    }

    class IpBoundQuotaCache {
        -JedisPool jedisPool
        -Map quotaStore
        -Map responseCache
        +tryAcquire(String) boolean
        +recordFetch(String, FetchResponse)
        +get(String) FetchResponse
        +demonstrateJedisShape()
    }

    class LegacyFetchClient {
        -String fetchEndpoint
        +fetchViaPut(FetchRequest) FetchResponse
        +fetchViaPost(FetchRequest) FetchResponse
    }

    class IsoExpiryParser {
        +parseExpiryTimestamp(String) Date
        +isExpired(String) boolean
    }

    class FetchRequest {
        -String account
        -String region
        -String brandID
    }

    class FetchResponse {
        -Map payload
        -String cacheKey
        -String expiresIn
    }

    BundleActivator --> FetchPolicyHandler
    FetchPolicyHandler --> PolicyXmlReader
    FetchPolicyHandler --> IpBoundQuotaCache
    FetchPolicyHandler --> LegacyFetchClient
    IpBoundQuotaCache --> FetchResponse
    IpBoundQuotaCache --> IsoExpiryParser
    LegacyFetchClient --> FetchRequest
    LegacyFetchClient --> FetchResponse
```

### Sequence Diagram: Dual Request Shapes with IP-Bound Quota

```mermaid
sequenceDiagram
    participant Client
    participant Handler as FetchPolicyHandler
    participant QuotaCache as IpBoundQuotaCache
    participant FetchClient as LegacyFetchClient
    participant Provider as External Provider

    Client->>Handler: handleRequest()
    Note over Handler: Extract client IP (192.168.1.100)

    Handler->>QuotaCache: tryAcquire(clientIp)
    QuotaCache->>QuotaCache: Prune timestamps older than 24h
    Note over QuotaCache: INV-PF-03: Rolling window (NOT calendar day)

    alt Quota Available (count < 24)
        QuotaCache->>QuotaCache: Record timestamp
        QuotaCache-->>Handler: true (acquired)
        Note over QuotaCache: INV-PF-02: Max 24 fetches per IP per 24h
    else Quota Exhausted
        QuotaCache-->>Handler: false (rejected)
        Handler-->>Client: Error: Rate limit exceeded
        Note over Handler: INV-X-02: Fault mapping
    end

    Handler->>QuotaCache: get(clientIp)
    alt Cache Hit & Not Expired
        QuotaCache->>IsoExpiryParser: isExpired(expiresIn)
        Note over IsoExpiryParser: INV-PF-04: SimpleDateFormat bug
        IsoExpiryParser-->>QuotaCache: false
        QuotaCache-->>Handler: FetchResponse (cached)
        Handler-->>Client: Success (from cache)
    else Cache Miss or Expired
        QuotaCache-->>Handler: null

        alt preferredVerb == PUT
            Note over Handler,FetchClient: INV-PF-01: Shape A - Query Parameters
            Handler->>FetchClient: fetchViaPut(request)
            FetchClient->>Provider: PUT /v1/data/fetch?account=...&region=...&brandID=...
            Provider-->>FetchClient: JSON {cacheKey, expiresIn, data}
            Note over FetchClient: INV-PF-04: expiresIn as raw ISO string
            FetchClient-->>Handler: FetchResponse
        else preferredVerb == POST
            Note over Handler,FetchClient: INV-PF-01: Shape B - JSON Body
            Handler->>FetchClient: fetchViaPost(request)
            FetchClient->>Provider: POST /v1/data/fetch + JSON body
            Provider-->>FetchClient: JSON {cacheKey, expiresIn, data}
            Note over FetchClient: INV-PF-04: expiresIn as raw ISO string
            FetchClient-->>Handler: FetchResponse
        end

        Handler->>QuotaCache: recordFetch(clientIp, response)
        Note over QuotaCache: INV-PF-05: Jedis shape visible but not connected
        Handler-->>Client: Success (fresh data)
    end
```

---

## Invariant Catalog

All 7 provider-fetch invariants (+ 2 cross-cutting) are encoded in this connector.

| **Invariant** | **Description** | **File Path** | **Method / Line** |
|---------------|-----------------|---------------|-------------------|
| **INV-PF-01** | Two coexisting request shapes: PUT (query params) + POST (JSON body) | `LegacyFetchClient.java` | `fetchViaPut()` lines 52-89<br>`fetchViaPost()` lines 94-133<br>`fetch-rest.xml` resources |
| **INV-PF-02** | Per-IP fetch quota: max N per IP per 24h rolling window (default N=24, IP-keyed counter) | `IpBoundQuotaCache.java` | `tryAcquire()` lines 50-85<br>`provider-fetch.xml` line 20 |
| **INV-PF-03** | Rolling window (NOT calendar day): track timestamps, evict entries older than 24h | `IpBoundQuotaCache.java` | `tryAcquire()` lines 66-73 (prune logic) |
| **INV-PF-04** | Response carries ISO-8601 timestamp `expiresIn` (String); parsing uses `SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSSZ")` with KNOWN Z-HANDLING BUG | `IsoExpiryParser.java` | Line 23 (format string)<br>Lines 29-52 (parse method)<br>`FetchResponse.java` line 23 (String field) |
| **INV-PF-05** | Cache references Jedis 2.x: imports + `JedisPool` field (not actually connected); shape of `jedis.get/setex` calls visible | `IpBoundQuotaCache.java` | Lines 8-9 (imports)<br>Line 30 (field)<br>Lines 119-131 (`demonstrateJedisShape()`) |
| **INV-X-01** | Policy handler reads timeout from WS-Policy XML via DOM parsing | `PolicyXmlReader.java` | `readTimeoutMillis()` lines 60-78<br>`FetchPolicyHandler.init()` line 44 |
| **INV-X-02** | Fault mapping rule declared in WS-Policy XML, enforced in Java | `provider-fetch.xml` | Lines 23-27<br>`FetchPolicyHandler.handleRequest()` line 103 |

---

## Legacy Smells Inventory

This connector exhibits legacy smells across **four dimensions**: Java language patterns, library choices, Akana-specific platform patterns, and API integration anti-patterns.

### Java Language Smells

| **Smell Tag** | **Category** | **Files Exhibiting** |
|---------------|--------------|----------------------|
| `Java8` | LANGUAGE | All `.java` files (source/target 1.8) |
| `raw-types` | LANGUAGE | `FetchResponse.java`, `IpBoundQuotaCache.java`, `LegacyFetchClient.java` |
| `StringBuffer` | LANGUAGE | `FetchRequest.java`, `FetchResponse.java`, `LegacyFetchClient.java` |
| `manual-nulls` | LANGUAGE | All handlers and clients (no Optional) |
| `verbose-try-catch-finally` | LANGUAGE | `PolicyXmlReader.java`, `LegacyFetchClient.java`, `FetchPolicyHandler.java` |
| `SimpleDateFormat` | LANGUAGE | `IsoExpiryParser.java` (INV-PF-04 intentional bug) |
| `Date-Calendar` | LANGUAGE | `IsoExpiryParser.java` (should use `Instant`/`OffsetDateTime`) |

### Library & Dependency Smells

| **Smell Tag** | **Category** | **Files Exhibiting** |
|---------------|--------------|----------------------|
| `httpclient-3.1` | LIBRARIES | `LegacyFetchClient.java` (EOL 2007, no connection pooling) |
| `DOM-parsing` | LIBRARIES | `PolicyXmlReader.java` (verbose javax.xml.parsers) |
| `Jedis-2.x-import-not-connected` | LIBRARIES | `IpBoundQuotaCache.java` (INV-PF-05 — shape visible, not wired) |
| `javax.*-never-jakarta` | LIBRARIES | All Java files (pre-Jakarta EE namespace) |

### Akana Platform & OSGi Smells

| **Smell Tag** | **Category** | **Files Exhibiting** |
|---------------|--------------|----------------------|
| `osgi-bundle-activator` | AKANA/PLATFORM | `BundleActivator.java` (manual service registration) |
| `fictional-policy-handler` | AKANA/PLATFORM | `PolicyHandler.java` (stub interface, not real Akana API) |
| `ws-policy-xml-config` | AKANA/PLATFORM | `provider-fetch.xml` (timeout, rate limits, fault mapping via DOM parsing) |
| `bundle-descriptor-wiring` | AKANA/PLATFORM | `bundle-descriptor.xml` (OSGi service registration) |
| `deployment-xml-scaffolding` | AKANA/PLATFORM | `deployment.xml` (Akana-specific deployment metadata) |

### API Integration Smells

| **Smell Tag** | **Category** | **Files Exhibiting** | **Why This Matters for API Transformation** |
|---------------|--------------|----------------------|---------------------------------------------|
| `dual-request-shapes` | API-PATTERN | `LegacyFetchClient.java` (PUT query params vs POST JSON body), `fetch-rest.xml` | **INV-PF-01**: Two HTTP verbs for same logical operation — external provider contract requires both. Standard refactoring tools cannot detect this is intentional, not accidental code duplication. |
| `ip-bound-rolling-quota` | API-PATTERN | `IpBoundQuotaCache.java` lines 50-85 | **INV-PF-02, INV-PF-03**: API rate limiting with 24h sliding window (NOT calendar day). Changing this to calendar-day breaks provider contract. |
| `stringly-typed-api-parsing` | API-PATTERN | `LegacyFetchClient.parseResponse()` lines 136-168 | Uses `indexOf()` for JSON field extraction instead of Jackson/Gson. Fragile to provider response schema changes. |
| `hardcoded-provider-endpoints` | API-PATTERN | `config.properties`, `LegacyFetchClient.java` | Provider URLs hardcoded, no environment-based externalization. |
| `java-enforces-xml-fault-rules` | API-PATTERN | `FetchPolicyHandler.handleRequest()` line 103 + `provider-fetch.xml` lines 23-27 | **INV-X-02**: Fault mapping declared in WS-Policy XML, enforced in Java. Contract dependency across artifacts. |
| `policy-xml-drives-timeout` | API-PATTERN | `PolicyXmlReader.readTimeoutMillis()` → `provider-fetch.xml` line 20 | **INV-X-01**: HTTP client timeout driven by WS-Policy XML. Changing XML changes API behavior. |
| `iso-timestamp-provider-contract` | API-PATTERN | `IsoExpiryParser.java`, `FetchResponse.expiresIn` | **INV-PF-04**: Provider returns ISO-8601 timestamp. SimpleDateFormat bug means parsing is broken, but **provider's format is the contract**. |
| `no-provider-contract-tests` | API-TESTING | Entire module | Zero tests validating integration contract with external provider (no mock provider, no WireMock stubs). |
| `no-multi-artifact-validation` | API-TESTING | Entire module | No tests ensuring Java code honors contracts declared in XML/XSD (e.g., timeout value, fault codes). |

### Code Quality & Testing Smells

| **Smell Tag** | **Category** | **Files Exhibiting** |
|---------------|--------------|----------------------|
| `hardcoded-endpoints` | PATTERNS | `config.properties`, `LegacyFetchClient.java` |
| `synchronized-blocks` | PATTERNS | `IpBoundQuotaCache.java` (hand-rolled concurrency, not Caffeine/Guava) |
| `System.out.println` | PATTERNS | 6 of 9 Java files (no SLF4J, no structured logging) |
| `NO-tests` | PATTERNS | **Zero test classes** (no JUnit, no Mockito, no integration tests) |

---

### Why These Smells Matter for ATX Demo

**Java-only refactoring tools** (OpenRewrite, SonarQube, IDEs) can fix:
- ✅ `StringBuffer` → `StringBuilder`
- ✅ `Date` → `Instant`
- ✅ Raw types → generics

**But they CANNOT detect or preserve:**
- ❌ **Dual request shapes are intentional** (INV-PF-01) — would flag as duplicate code
- ❌ **Rolling window is NOT calendar day** (INV-PF-03) — would miss the pruning logic semantics
- ❌ **ISO parsing bug is tied to provider's timestamp format** (INV-PF-04) — would fix the bug without understanding the provider contract
- ❌ **Timeout value flows from XML → Java** (INV-X-01) — would refactor PolicyXmlReader without tracing the XML dependency
- ❌ **Fault mapping rules are split across XML and Java** (INV-X-02) — would not validate consistency

**ATX's value**: Comprehends **multi-artifact API contracts** (Java ↔ XML ↔ REST endpoint definitions) and preserves them during modernization.

---

## Build Instructions

**Prerequisites:**
- Java 8+ (tested with OpenJDK 25)
- Maven 3.x

**Compile:**
```bash
export JAVA_HOME=/opt/homebrew/Cellar/openjdk/25.0.2/libexec/openjdk.jdk/Contents/Home
mvn -q -DskipTests -pl provider-fetch-connector compile
```

**Package (builds both modules):**
```bash
mvn -q -DskipTests package
```

**Expected Output:**
- Compiled classes in `target/classes/`
- JAR: `target/provider-fetch-connector-1.0.0-SNAPSHOT.jar`
- No test execution (tests intentionally omitted)

**Note:** OSGi core and Jedis dependencies are `provided` scope — bundle expects OSGi framework and Redis at runtime (neither actually used in demo).

---

## ATX Showcase Hints

When demonstrating this connector with ATX, highlight these aspects during comprehension:

### 1. **Dual Request Shapes (INV-PF-01)**
Point ATX at `LegacyFetchClient.java`. Ask ATX to:
- Identify the two methods (`fetchViaPut` and `fetchViaPost`)
- Explain why both exist for the same logical operation
- Trace how `FetchPolicyHandler` selects between them (lines 110-119)
- Cross-reference with `fetch-rest.xml` showing both endpoint definitions
- Recommend consolidation strategy (e.g., single method with enum parameter)

### 2. **IP-Bound Rolling-Window Quota (INV-PF-02, INV-PF-03)**
Point ATX at `IpBoundQuotaCache.tryAcquire()` lines 50-85. Ask ATX to:
- Identify the quota enforcement logic (lines 75-81)
- Explain the rolling window pruning (lines 66-73)
- Clarify why this is NOT a calendar-day limit
- Trace how the limit value flows from XML → PolicyXmlReader → IpBoundQuotaCache
- Recommend modern alternatives (e.g., Bucket4j, Resilience4j RateLimiter, Redis with sliding window)

### 3. **ISO-8601 Timestamp Bug (INV-PF-04)**
Point ATX at `IsoExpiryParser.java` lines 16-23 (comment + format string). Ask ATX to:
- Identify the intentional bug in the SimpleDateFormat pattern
- Explain why `"yyyy-MM-dd'T'HH:mm:ss.SSSZ"` does NOT correctly parse trailing `Z`
- Trace where the raw ISO string flows: `LegacyFetchClient` → `FetchResponse.expiresIn` → `IsoExpiryParser`
- Suggest fix: Use Java 8+ `DateTimeFormatter.ISO_INSTANT` or correct the pattern to `"yyyy-MM-dd'T'HH:mm:ss.SSS'Z'"`
- Recommend broader modernization: Replace `Date` with `Instant`/`OffsetDateTime`

### 4. **Jedis Reference Shape (INV-PF-05)**
Point ATX at `IpBoundQuotaCache.java` lines 8-9 (imports), line 30 (field), lines 119-131 (stub method). Ask ATX to:
- Identify the Jedis 2.x import and `JedisPool` field declaration
- Explain why the field is `null` with comment "not connected"
- Analyze the `demonstrateJedisShape()` method to understand intended usage pattern
- Trace the *actual* storage implementation (synchronized HashMap, lines 32-34)
- Recommend modernization: Replace hand-rolled cache with Spring Cache abstraction + Redis, or use Caffeine for local cache

### 5. **Policy-Driven Rate Limit (INV-X-01, INV-PF-02)**
Point ATX at `PolicyXmlReader.readRateLimitPerIp()` lines 89-104 and `provider-fetch.xml` line 20. Ask ATX to:
- Explain how the rate limit value flows from XML → Java
- Identify the DOM parsing pattern (same smell as catalog-sync)
- Suggest externalized configuration (Spring Boot properties, Consul, environment variables)

### 6. **Crude JSON Parsing**
Point ATX at `LegacyFetchClient.parseResponse()` lines 136-168 (indexOf-based parsing). Ask ATX to:
- Identify the "stringly-typed" parsing smell (same as catalog-sync)
- Recommend Jackson or Gson with proper DTO binding
- Suggest adding error handling and validation

### 7. **Modernization Opportunity**
After comprehension, ask ATX to generate a modernization plan:
- **Consolidate dual request shapes**: Single handler method with strategy pattern or content negotiation
- **Replace hand-rolled quota cache**: Use Resilience4j RateLimiter or Bucket4j with Redis backend
- **Fix ISO timestamp parsing**: Replace SimpleDateFormat with `DateTimeFormatter.ISO_INSTANT`
- **Replace HttpClient 3.1**: Use Spring WebClient (reactive) or OkHttp
- **Replace DOM parsing**: Use Spring `@ConfigurationProperties` with YAML
- **Add Jedis or remove**: Either wire up real Redis with Jedis 4+ or remove unused references
- **Add unit tests**: JUnit 5 + Mockito, verify quota logic and dual shapes independently

---

## File Manifest

```
provider-fetch-connector/
├── pom.xml
├── README.md (this file)
└── src/main/
    ├── java/com/
    │   ├── akana/policy/
    │   │   └── PolicyHandler.java          # Fictional Akana stub (shared)
    │   └── lg/akana/fetch/
    │       ├── BundleActivator.java         # OSGi lifecycle
    │       ├── FetchPolicyHandler.java      # Main orchestrator
    │       ├── IpBoundQuotaCache.java       # INV-PF-02, INV-PF-03, INV-PF-05
    │       ├── IsoExpiryParser.java         # INV-PF-04 (intentional bug)
    │       ├── LegacyFetchClient.java       # INV-PF-01, INV-PF-04
    │       ├── model/
    │       │   ├── FetchRequest.java        # Request DTO
    │       │   └── FetchResponse.java       # Response DTO (raw ISO string)
    │       └── util/
    │           └── PolicyXmlReader.java     # INV-X-01, INV-PF-02
    └── resources/
        ├── META-INF/MANIFEST.MF
        ├── akana/
        │   ├── bundle-descriptor.xml
        │   ├── deployment.xml
        │   ├── policy/provider-fetch.xml    # WS-Policy (INV-X-01, INV-X-02, INV-PF-02)
        │   └── service/
        │       └── fetch-rest.xml           # INV-PF-01 (dual endpoints)
        └── config.properties
```

---

## Key Differences from Catalog Sync Connector

| **Aspect** | **Catalog Sync** | **Provider Fetch** |
|------------|------------------|--------------------|
| **Provenance** | Production Example 1 (chained OAuth flow) | Production Example 2 (IP-bound token cache) |
| **Core Pattern** | Two-step REST→SOAP chain with parent-child cache cascade | Dual HTTP verbs (PUT/POST) with IP-bound rolling quota |
| **Cache Logic** | Hand-rolled synchronized HashMap with TTL cascade (INV-CS-04, INV-CS-05) | Hand-rolled synchronized HashMap with timestamp pruning (INV-PF-03) |
| **External Dep** | None (fictional) | Jedis 2.9.0 imported but not connected (INV-PF-05) |
| **Parsing Bug** | None | SimpleDateFormat Z-handling bug (INV-PF-04) |
| **Protocol** | REST + SOAP | REST only (dual shapes) |
| **Invariants** | 7 (CS-01 to CS-05, X-01, X-02) | 7 (PF-01 to PF-05, X-01, X-02) |

---

**End of README**
