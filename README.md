# Akana Legacy Connectors

**🚨 NOT FOR PRODUCTION — Synthetic Demo Asset for AWS Transform Custom (ATX) Showcase 🚨**

---

## What This Repository Is

This repository contains **two mock Akana OSGi custom connector bundles** built exclusively for a live AWS Transform Custom (ATX) sales demo. These bundles mimic the structural patterns, technical debt, and artifact shape of a production Akana API gateway platform while containing **no real authentication code**, **no production business logic**, and **no actual network connections**.

The purpose is to demonstrate ATX's ability to:
1. **Comprehend** complex legacy integration patterns encoded in Java + XML
2. **Preserve** critical business invariants during transformation
3. **Modernize** hand-rolled infrastructure code to industry-standard libraries
4. **Scale** the approach across multiple production custom connectors

---

## Provenance

Both connectors are **re-skins of actual production example code** shared for the demo. The structural patterns, cache behaviors, and technical debt transfer verbatim from real production examples. Only the domain verbs have been changed:

- **Catalog Sync Connector**: Re-skin of production example (originally a chained OAuth2 token + session handle flow)
- **Provider Fetch Connector**: Re-skin of production example (originally an IP-bound rate-limited OAuth token cache)

Authentication verbs → Business verbs. Same patterns, same smells, same invariants.

---

## Repository Structure

```
akana-legacy-connectors/
├── README.md (this file)
├── pom.xml (parent POM, Java 8, legacy deps)
├── context/
│   └── PROJECT_BRIEF.md
├── docs/
│   ├── DEMO_SCRIPT.md          # Live walkthrough script for SA
│   ├── ATX_TALK_TRACK.md       # Conceptual framing + objection handling
│   └── INVARIANT_TRACE.md      # Per-invariant traceability table
├── catalog-sync-connector/
│   ├── README.md               # Detailed module docs
│   ├── pom.xml
│   └── src/main/
│       ├── java/               # 10 classes (models, cache, clients, handler)
│       └── resources/          # MANIFEST.MF, WS-Policy XML, WSDL, XSD, config
└── provider-fetch-connector/
    ├── README.md               # Detailed module docs
    ├── pom.xml
    └── src/main/
        ├── java/               # 9 classes (models, quota cache, clients, handler)
        └── resources/          # MANIFEST.MF, WS-Policy XML, REST descriptor, config
```

---

## The Two Connectors

### 1. Catalog Sync Connector ([`catalog-sync-connector/README.md`](catalog-sync-connector/README.md))

Implements a **chained two-step REST→SOAP catalog synchronization flow** with **parent-child cache cascading**:

1. REST call fetches a catalog session handle
2. SOAP `startCatalogSessionWithHandle` uses that handle to retrieve paged catalog results
3. Hand-rolled synchronized HashMap cache stores session handles (parent) and paged cursors (child)
4. When a parent session expires or is force-evicted, **all child cursors are invalidated immediately** (cascade)

**Key Invariants**: INV-CS-01 (chained call), INV-CS-02 (responseCode == 0), INV-CS-03 (exact field names), INV-CS-04 (TTL cascade), INV-CS-05 (hand-rolled cache)

**Legacy Smells**: Apache HttpClient 3.1, hand-rolled SOAP via StringBuffer, DOM parsing, synchronized HashMap, verbose try/catch/finally, System.out.println audit, no tests

---

### 2. Provider Fetch Connector ([`provider-fetch-connector/README.md`](provider-fetch-connector/README.md))

Implements **dual coexisting request shapes (PUT + POST)** for the same logical operation with **IP-bound rolling-window rate limiting**:

1. Two HTTP methods exist for the same fetch: PUT with query parameters, POST with JSON body
2. Both methods call the same provider endpoint and return the same response shape
3. Per-IP quota enforced: max 24 fetches per IP per 24-hour rolling window (NOT calendar day)
4. Response carries ISO-8601 timestamp parsed with SimpleDateFormat — **intentional Z-handling bug preserved**
5. References Jedis 2.9.0 with JedisPool field declared but not connected (shape visible for ATX)

**Key Invariants**: INV-PF-01 (dual shapes), INV-PF-02 (per-IP quota), INV-PF-03 (rolling window), INV-PF-04 (ISO bug), INV-PF-05 (Jedis shape)

**Legacy Smells**: Apache HttpClient 3.1, crude indexOf JSON parsing, SimpleDateFormat bug, hand-rolled quota cache with timestamp pruning, Jedis 2.x import not connected, synchronized HashMap, no tests

---

## Complete Invariant Catalog

All 12 invariants are encoded across the two connectors. Each invariant is tagged in file headers and mapped in module READMEs.

| **ID** | **Connector** | **Description** | **Primary Location** |
|--------|---------------|-----------------|----------------------|
| **INV-CS-01** | Catalog Sync | Chained two-step call: REST handle fetch → SOAP startCatalogSessionWithHandle | `CatalogSyncPolicyHandler.handleRequest()` |
| **INV-CS-02** | Catalog Sync | Response envelope success: `responseCode == 0` (exact field name) | `CatalogResponse.isSuccess()`, `catalog.xsd` |
| **INV-CS-03** | Catalog Sync | Response envelope carries exact fields: `handle`, `locale`, `newAlert` | `CatalogResponse` fields, `catalog.xsd` |
| **INV-CS-04** | Catalog Sync | Parent-child TTL cascade: parent expiry invalidates all children immediately | `HandleCursorCache.getHandle()` + `invalidateChildrenOfInternal()` |
| **INV-CS-05** | Catalog Sync | Hand-rolled in-memory cache: synchronized HashMap, no external lib | `HandleCursorCache` entire class |
| **INV-PF-01** | Provider Fetch | Two coexisting request shapes: PUT (query params) + POST (JSON body) | `LegacyFetchClient.fetchViaPut()` + `fetchViaPost()` |
| **INV-PF-02** | Provider Fetch | Per-IP fetch quota: max N per IP per 24h (default 24), IP-keyed counter | `IpBoundQuotaCache.tryAcquire()` |
| **INV-PF-03** | Provider Fetch | Rolling window (NOT calendar day): prune timestamps older than 24h | `IpBoundQuotaCache.tryAcquire()` prune logic |
| **INV-PF-04** | Provider Fetch | ISO-8601 timestamp as String, SimpleDateFormat with Z-handling bug | `IsoExpiryParser` format string, `FetchResponse.expiresIn` |
| **INV-PF-05** | Provider Fetch | Jedis 2.x reference: imports + JedisPool field (not connected), shape visible | `IpBoundQuotaCache` imports, field, `demonstrateJedisShape()` |
| **INV-X-01** | Both (cross-cutting) | Policy handler reads timeout from WS-Policy XML via DOM parsing | `PolicyXmlReader.readTimeoutMillis()` in both modules |
| **INV-X-02** | Both (cross-cutting) | Fault mapping rule declared in WS-Policy XML, enforced in Java | `*-policy.xml` faultMapping elements, handler error paths |

---

## Legacy Smells Inventory

Every connector exhibits multiple categories of legacy technical debt.

| **Category** | **Smells** | **Rationale** |
|--------------|------------|---------------|
| **LANGUAGE** | Java 8, raw types, anonymous inner classes, StringBuffer, manual nulls, verbose try/catch/finally, Date+Calendar+SimpleDateFormat | Pre-modern Java idioms; no generics, no try-with-resources, no java.time |
| **LIBRARIES** | Apache HttpClient 3.1, commons-logging, javax.xml.ws hand-wired JAX-WS, DOM via org.w3c.dom, Jedis 2.9.0, javax.* (never jakarta.*) | Legacy dependencies; HttpClient 3.x EOL 2007, Jedis 2.x lacks connection pooling improvements, javax.* namespace deprecated |
| **PATTERNS** | Hardcoded endpoints in .properties, hand-rolled synchronized caches, Thread.sleep retry loops, System.out.println audit, NO tests | Anti-patterns; no externalized config, no cache abstraction, no structured logging, no test coverage |
| **SCAFFOLDING** | BundleActivator stub, fictional com.akana.policy.PolicyHandler base, service registration via bundle-descriptor.xml | OSGi ceremony; tight coupling to Akana platform contracts |

---

## Build Instructions

**Prerequisites:**
- Java 8+ (tested with OpenJDK 25)
- Maven 3.x

**Build both modules:**
```bash
export JAVA_HOME=/path/to/openjdk/home
mvn clean package -DskipTests
```

**Build single module:**
```bash
mvn -pl catalog-sync-connector compile
mvn -pl provider-fetch-connector compile
```

**Expected output:**
- `catalog-sync-connector/target/catalog-sync-connector-1.0.0-SNAPSHOT.jar`
- `provider-fetch-connector/target/provider-fetch-connector-1.0.0-SNAPSHOT.jar`

**Note:** No tests to run. OSGi and Jedis dependencies are `provided` scope.

---

## Architecture: API Gateway Integration Transformation

This repository demonstrates **API gateway integration pattern transformation**, not just Java code modernization. The architecture shows how legacy Akana OSGi connectors mediate between the API Gateway and external provider APIs through multi-artifact integration contracts.

### System Architecture Diagram

```
┌─────────────────────────────────────────────────────────────────────────────────┐
│                          AKANA API GATEWAY PLATFORM                              │
│                        (OSGi Runtime / Policy Engine)                            │
└────────────────┬────────────────────────────────┬────────────────────────────────┘
                 │                                │
                 │ OSGi Service Registration      │ OSGi Service Registration
                 │ (bundle-descriptor.xml)        │ (bundle-descriptor.xml)
                 ▼                                ▼
    ┌────────────────────────────┐  ┌────────────────────────────────┐
    │  CATALOG-SYNC-CONNECTOR    │  │  PROVIDER-FETCH-CONNECTOR      │
    │  (OSGi Bundle)             │  │  (OSGi Bundle)                 │
    │  ┌──────────────────────┐  │  │  ┌──────────────────────────┐ │
    │  │ BundleActivator      │  │  │  │ BundleActivator          │ │
    │  │ (OSGi Lifecycle)     │  │  │  │ (OSGi Lifecycle)         │ │
    │  └──────────┬───────────┘  │  │  └──────────┬───────────────┘ │
    │             │               │  │             │                 │
    │  ┌──────────▼───────────┐  │  │  ┌──────────▼─────────────┐   │
    │  │ CatalogSyncPolicy    │  │  │  │ FetchPolicyHandler     │   │
    │  │ Handler              │  │  │  │                        │   │
    │  │ (PolicyHandler impl) │  │  │  │ (PolicyHandler impl)   │   │
    │  └──┬────────────────┬──┘  │  │  └──┬──────────────────┬──┘   │
    │     │                │      │  │     │                  │       │
    │     │ Reads Config   │Enforces│ │   │ Reads Config     │Enforces│
    │     ▼                ▼      │  │     ▼                  ▼       │
    │  ┌──────────────┐ ┌────────┐│  │  ┌──────────────┐ ┌────────┐ │
    │  │PolicyXml     │ │WS-Policy││  │  │PolicyXml     │ │WS-Policy││
    │  │Reader        │ │XML      ││  │  │Reader        │ │XML      ││
    │  │(DOM Parser)  │ │(Config) ││  │  │(DOM Parser)  │ │(Config) ││
    │  └──────┬───────┘ └────────┘│  │  └──────┬───────┘ └────────┘ │
    │         │                    │  │         │                    │
    │         │ timeout=30000ms    │  │         │ timeout=30000ms    │
    │         │ parentTTL=3600s    │  │         │ rateLimit=24/24h   │
    │         │ childTTL=900s      │  │         │                    │
    │         │                    │  │         │                    │
    │  ┌──────▼──────────────────┐ │  │  ┌──────▼──────────────────┐│
    │  │ INTEGRATION LAYER      │ │  │  │ INTEGRATION LAYER        ││
    │  │                        │ │  │  │                          ││
    │  │ ┌──────────────────┐  │ │  │  │ ┌────────────────────┐   ││
    │  │ │HandleCursorCache │  │ │  │  │ │IpBoundQuotaCache   │   ││
    │  │ │ (Synchronized    │  │ │  │  │ │ (Rolling Window)   │   ││
    │  │ │  HashMap)        │  │ │  │  │ │ ┌────────────────┐ │   ││
    │  │ │ • Parent: Handle │  │ │  │  │ │ │ Jedis 2.x      │ │   ││
    │  │ │ • Child: Cursors │  │ │  │  │ │ │ (Reference     │ │   ││
    │  │ │ • CASCADE Logic  │  │ │  │  │ │ │  Shape Only)   │ │   ││
    │  │ └──────────────────┘  │ │  │  │ └─┴────────────────┴─┘   ││
    │  │                        │ │  │  │                          ││
    │  │ ┌──────────────────┐  │ │  │  │ ┌────────────────────┐   ││
    │  │ │SessionHandle     │  │ │  │  │ │LegacyFetchClient   │   ││
    │  │ │Client            │  │ │  │  │ │ ┌────────────────┐ │   ││
    │  │ │(HttpClient 3.1)  │  │ │  │  │ │ │fetchViaPut()   │ │   ││
    │  │ │ REST → Handle    │  │ │  │  │ │ │(Query Params)  │ │   ││
    │  │ └──────────────────┘  │ │  │  │ └─┴────────────────┴─┘   ││
    │  │         │              │ │  │  │ ┌────────────────────┐   ││
    │  │         ▼              │ │  │  │ │fetchViaPost()      │   ││
    │  │ ┌──────────────────┐  │ │  │  │ │(JSON Body)         │   ││
    │  │ │CatalogSoapClient │  │ │  │  │ └────────────────────┘   ││
    │  │ │(StringBuffer     │  │ │  │  │                          ││
    │  │ │ SOAP Builder)    │  │ │  │  │ ┌────────────────────┐   ││
    │  │ │ SOAP → Data      │  │ │  │  │ │IsoExpiryParser     │   ││
    │  │ └──────────────────┘  │ │  │  │ │(SimpleDateFormat   │   ││
    │  │         │              │ │  │  │ │ with Z bug)        │   ││
    │  │         ▼              │ │  │  │ └────────────────────┘   ││
    │  │ ┌──────────────────┐  │ │  │  └──────────────────────────┘│
    │  │ │Response Parser   │  │ │  └──────────────────────────────┘
    │  │ │ (DOM + XSD)      │  │ │             │
    │  │ │ • responseCode   │  │ │             │
    │  │ │ • handle         │  │ │             ▼
    │  │ │ • locale         │  │ │  HTTP Request (PUT or POST)
    │  │ │ • newAlert       │  │ │  With Rate Limiting (24/IP/24h)
    │  │ └──────────────────┘  │ │
    │  └───────────────────────┘ │
    │             │               │
    │             ▼               │
    │  HTTP REST → SOAP Chain     │
    │  (INV-CS-01)                │
    └─────────────┬───────────────┘
                  │
                  │ Multi-Protocol External Calls
                  │ (REST + SOAP)
                  ▼
    ┌─────────────────────────────────────────────────────────────┐
    │                EXTERNAL PROVIDER APIs                        │
    │  ┌──────────────────────┐  ┌──────────────────────────────┐ │
    │  │ Catalog REST API     │  │ Provider Data API            │ │
    │  │ (Session Handle)     │  │ (Dual Shapes: PUT/POST)      │ │
    │  └──────────────────────┘  └──────────────────────────────┘ │
    │  ┌──────────────────────┐                                    │
    │  │ Catalog SOAP API     │                                    │
    │  │ (startCatalogSession)│                                    │
    │  └──────────────────────┘                                    │
    └─────────────────────────────────────────────────────────────┘

LEGEND:
───────  Control Flow / Dependency
┌─────┐  Component Boundary
• • •    Key Invariant Enforcement Point
```

### Multi-Artifact Integration Contract

Each connector is NOT just Java code — it's an **integration contract** defined across multiple artifact types:

```
CATALOG-SYNC CONNECTOR CONTRACT:
┌────────────────────────────────────────────────────────────────┐
│ Java Code ←→ WS-Policy XML ←→ WSDL ←→ XSD ←→ Properties       │
│                                                                 │
│ CatalogSyncPolicyHandler.readTimeoutMillis()                   │
│          ↓                                                      │
│ PolicyXmlReader.readTimeoutMillis()                            │
│          ↓                                                      │
│ catalog-sync.xml: <lg:timeout millis="30000"/>                 │
│          ↓                                                      │
│ Applied to HttpClient connection timeout                       │
│                                                                 │
│ CatalogResponse.isSuccess()                                    │
│          ↓                                                      │
│ return responseCode == 0;  // INV-CS-02                        │
│          ↑                                                      │
│ catalog.xsd: <xs:element name="responseCode" type="xs:int"/>   │
│          ↑                                                      │
│ catalog-sync.xml: <lg:rule providerCode="0" outcome="success"/>│
│                                                                 │
│ Field Name Contract (INV-CS-03):                               │
│ Java: catalogResponse.getHandle(), getLocale(), isNewAlert()   │
│   ↕                                                             │
│ XSD:  <xs:element name="handle"/>, name="locale"/>, etc.       │
│   ↕                                                             │
│ SOAP Response parsing expects EXACT field names                │
└────────────────────────────────────────────────────────────────┘

PROVIDER-FETCH CONNECTOR CONTRACT:
┌────────────────────────────────────────────────────────────────┐
│ Java Code ←→ WS-Policy XML ←→ REST Descriptor ←→ Properties   │
│                                                                 │
│ Dual Request Shapes (INV-PF-01):                               │
│ LegacyFetchClient.fetchViaPut(request)                         │
│          → PUT /v1/data/fetch?account=X&region=Y&brandID=Z     │
│ LegacyFetchClient.fetchViaPost(request)                        │
│          → POST /v1/data/fetch {JSON body}                     │
│          ↑                                                      │
│ fetch-rest.xml defines BOTH operation shapes                   │
│                                                                 │
│ Rate Limit Contract (INV-PF-02):                               │
│ IpBoundQuotaCache.tryAcquire(ip)                               │
│          ↓                                                      │
│ provider-fetch.xml: <lg:rateLimit perIpPer24h="24"/>           │
│          ↓                                                      │
│ Rolling window timestamp pruning (INV-PF-03)                   │
└────────────────────────────────────────────────────────────────┘
```

### What ATX Must Preserve During Transformation

This is **NOT** a Java syntax upgrade. This is **API integration contract preservation**:

| **Artifact Type** | **Current (Legacy)** | **ATX Modernization** | **Invariant Preserved** |
|-------------------|----------------------|-----------------------|-------------------------|
| **HTTP Client** | Apache HttpClient 3.1 (EOL 2007) | OkHttp 4.x or Spring WebClient | Timeout from XML still applied |
| **SOAP Client** | StringBuffer manual envelope building | JAX-WS generated client from WSDL | Field names (`responseCode`, `handle`, `locale`, `newAlert`) enforced by XSD |
| **Cache** | Synchronized HashMap with manual cascade | Caffeine with RemovalListener | Parent expiry → child invalidation (INV-CS-04) |
| **Config** | DOM parsing of WS-Policy XML | Spring `@ConfigurationProperties` + YAML | Same timeout/TTL values, different source |
| **Quota** | Hand-rolled timestamp pruning | Resilience4j RateLimiter or Bucket4j | 24-hour **rolling** window (not calendar day) |
| **Timestamp** | SimpleDateFormat with Z bug | Java 8+ `Instant.parse()` | **Fix the bug** (this IS the modernization) |
| **Dual Shapes** | Two separate methods | Strategy pattern with common interface | Both PUT and POST still supported |

### ATX Transformation Value Proposition

**Manual Refactoring Risk:**
- Engineer replaces `HashMap` with `Caffeine` → forgets cascade logic → stale cursors leak → memory issues in production
- Engineer "fixes" SimpleDateFormat → doesn't realize the bug is **intentional workaround** → breaks provider contract
- Engineer consolidates dual shapes → removes POST endpoint → breaks clients using POST

**ATX Approach:**
1. **Comprehend** the multi-artifact contract (Java ↔ XML ↔ XSD ↔ WSDL)
2. **Detect** invariants by tracing data flow (handle from REST → SOAP parameter)
3. **Generate tests** that prove invariants (cache cascade test, dual-shape test)
4. **Propose transformation** with explicit invariant preservation strategy
5. **Human-in-the-loop approval** of each change

**Result:** Modernized implementation, identical behavior, preserved contract.

---

## Why This Is API Integration Transformation (Not Java Version Upgrade)

### The Critical Distinction

**Java upgrade tools (OpenRewrite, SonarQube, Dependabot) can modernize syntax but cannot preserve API integration contracts.**

This repository demonstrates patterns that require **semantic understanding of multi-protocol API orchestration**, not just code refactoring.

### What Makes This API Transformation

#### 1. **Multi-Protocol Integration Patterns**

The catalog-sync connector chains **REST → SOAP** calls where the handle from step 1 becomes a parameter in step 2:

```java
// Step 1: REST call
SessionHandle handle = restClient.fetchHandle();

// Step 2: SOAP call using that handle
CatalogResponse response = soapClient.startCatalogSessionWithHandle(handle.getHandle());
```

**Why this matters:**
- This is an **API orchestration pattern**, not a Java idiom
- Breaking the chain breaks the integration contract with the external provider
- OpenRewrite cannot detect "variable from method A must be passed to method B in this specific order"

#### 2. **External Contract Dependencies Across Artifact Types**

Field names are **contract-enforced** across multiple artifact types:

```
Provider XSD Schema:          Java Model:              WS-Policy Fault Mapping:
<xs:element                   public int               <lg:rule
  name="responseCode"           getResponseCode()        providerCode="0"
  type="xs:int"/>                                        outcome="success"/>
```

**Why this matters:**
- Renaming `responseCode` → `statusCode` in Java breaks the **SOAP unmarshalling contract**
- The provider owns the XSD schema; you must parse their exact field names
- This is **API contract enforcement**, not refactoring flexibility

#### 3. **API-Specific Behavioral Invariants**

| **Invariant** | **What It Preserves** | **Why Java Tools Miss It** |
|---------------|----------------------|---------------------------|
| **INV-CS-04**: Parent-child cache cascade | When session expires, all derived cursors invalidate immediately | Prevents stale API calls with expired credentials (security/correctness) |
| **INV-PF-01**: Dual request shapes (PUT/POST) | Provider API accepts both HTTP methods for backward compatibility | Consolidating to one method breaks existing clients using the other |
| **INV-PF-03**: Rolling 24-hour window | Quota enforcement uses sliding window, not calendar-day reset | Provider's rate limit terms of service |
| **INV-PF-04**: SimpleDateFormat Z-handling bug | Parser quirk matches provider's ISO-8601 format variation | "Fixing" the bug breaks timestamp parsing for this specific provider |

**Why this matters:**
- These are **API adapter behaviors**, not code smells
- They exist because of **external provider requirements**
- Standard refactoring tools see "hand-rolled cache" or "duplicate methods" and suggest removal
- Removing them breaks the API integration

#### 4. **Configuration-Driven API Behavior**

Timeout values flow from XML → Java → HTTP client:

```
WS-Policy XML:                   Java Parser:                HTTP Client:
<lg:timeout                      int timeout =               httpClient.setConnectionTimeout(
  millis="30000"/>                 xmlReader.read();           timeout);
```

**Why this matters:**
- Changing the XML element name breaks the configuration contract
- Moving to YAML requires preserving the same timeout semantics
- This is **declarative API configuration**, not hard-coded values

### What Standard Java Tools Cannot Detect

| **Tool** | **What It Modernizes** | **What It Breaks** |
|----------|------------------------|-------------------|
| **OpenRewrite** | Changes `Date` → `Instant` | Doesn't know the date format is tied to provider's API timestamp format (INV-PF-04) |
| **SonarQube** | Flags `Map` raw types | Doesn't know the Map stores parent-child session relationships that cascade (INV-CS-04) |
| **Dependabot** | Updates HttpClient 3.1 → 5.x | Doesn't preserve timeout configuration source (XML) or fault mapping rules (INV-X-01) |
| **IntelliJ IDEA** | Suggests consolidating duplicate methods | Doesn't know both PUT and POST are required for API backward compatibility (INV-PF-01) |
| **GitHub Copilot** | Suggests try-with-resources | Doesn't detect that manual SOAP cleanup order matters for session lifecycle |

### ATX's Unique Capability: Multi-Artifact Integration Comprehension

ATX detects patterns that span **Java ↔ XML ↔ XSD ↔ WSDL**:

✅ **Cross-file data flow**: "This handle variable flows from REST response → SOAP request parameter" (INV-CS-01)
✅ **Cross-artifact field contracts**: "Field name `responseCode` appears in XSD schema, Java model, and fault mapping XML" (INV-CS-02)
✅ **API compatibility patterns**: "Two HTTP methods exist for same endpoint → this is dual-shape provider support" (INV-PF-01)
✅ **Lifecycle dependencies**: "Cache eviction triggers child invalidation → prevents stale API credentials" (INV-CS-04)
✅ **Provider-specific quirks**: "SimpleDateFormat bug is a workaround for provider's timestamp format" (INV-PF-04)

**These are API integration semantics, not Java language semantics.**

### The Business Impact

**If this were just Java syntax upgrade:**
- Replace `StringBuffer` → `StringBuilder` ✅
- Replace `Date` → `Instant` ✅
- Add generics to raw types ✅
- **Estimated effort:** 2 hours with OpenRewrite per connector

**But it's API integration transformation:**
- Preserve REST→SOAP chaining ✅
- Preserve exact field names matching provider XSD ✅
- Preserve dual request shapes for backward compatibility ✅
- Preserve session cascade to prevent stale API calls ✅
- Preserve provider timestamp format quirks ✅
- **Estimated effort:** 2 weeks of manual analysis per connector **OR** hours with ATX

**Scale Impact:**
- **30+ connectors** in production (typical enterprise)
- **Manual approach:** 15+ engineer-months
- **ATX approach:** 4-6 weeks with human-in-the-loop review
- **Risk reduction:** ATX generates tests that prove invariants; manual refactoring relies on engineer memory

**ATX preserves the API handshake between your gateway and external providers while modernizing the implementation.**

---

## License

NOT FOR PRODUCTION. Synthetic demo asset only. Not licensed for use outside of AWS Transform Custom showcase.

---

**End of README**
