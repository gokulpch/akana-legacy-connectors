# Catalog Sync Connector

**🚨 NOT FOR PRODUCTION — Synthetic Demo Asset for AWS Transform Custom (ATX) Showcase 🚨**

---

## Purpose

This OSGi bundle is a **mock Akana custom connector** built exclusively for a live ATX sales demo with a customer. It mimics the structural patterns, technical debt, and artifact shape of a production Akana API gateway platform while containing **no real authentication code** and **no production business logic**.

The connector implements a **chained two-step catalog synchronization flow** with **parent-child cache cascading** to demonstrate ATX's ability to comprehend complex legacy integration patterns and modernize them in real-time.

---

## Provenance

This connector is a **re-skin of Production Example 1**, originally an OAuth2 token + session handle flow. The authentication verbs have been replaced with catalog synchronization verbs:

- **Original**: REST call fetches OAuth token → SOAP call exchanges token for session handle → cache cascade invalidates child handles when parent token expires
- **Re-skinned**: REST call fetches catalog session handle → SOAP call uses handle to retrieve paged catalog results → cache cascade invalidates child cursors when parent session expires

The structural patterns, cache behavior, and technical debt transfer verbatim from the original example.

---

## Architecture

### Class Diagram

```mermaid
classDiagram
    class BundleActivator {
        +start(BundleContext)
        +stop(BundleContext)
    }

    class CatalogSyncPolicyHandler {
        -PolicyXmlReader policyReader
        -HandleCursorCache cache
        -SessionHandleClient handleClient
        -CatalogSoapClient soapClient
        +init()
        +handleRequest(Object, Object)
        +destroy()
    }

    class PolicyXmlReader {
        -Document policyDoc
        +readTimeoutMillis() int
        +readParentTtlSeconds() long
        +readChildTtlSeconds() long
    }

    class HandleCursorCache {
        -Map handles
        -Map cursorsByParent
        +putHandle(String, SessionHandle)
        +getHandle(String) SessionHandle
        +putCursor(String, CatalogCursor)
        +getCursor(String, String) CatalogCursor
        +invalidateChildrenOf(String)
    }

    class SessionHandleClient {
        -String handleEndpoint
        +fetchHandle() SessionHandle
    }

    class CatalogSoapClient {
        -String soapEndpoint
        +startCatalogSessionWithHandle(String) CatalogResponse
    }

    class SessionHandle {
        -String handle
        -long issuedAtMillis
        -long ttlMillis
        +isExpired() boolean
    }

    class CatalogCursor {
        -String cursorId
        -String parentHandle
        -long issuedAtMillis
        -long ttlMillis
        -int pageOffset
        +isExpired() boolean
    }

    class CatalogResponse {
        -int responseCode
        -String handle
        -String locale
        -boolean newAlert
        -List items
        +isSuccess() boolean
    }

    BundleActivator --> CatalogSyncPolicyHandler
    CatalogSyncPolicyHandler --> PolicyXmlReader
    CatalogSyncPolicyHandler --> HandleCursorCache
    CatalogSyncPolicyHandler --> SessionHandleClient
    CatalogSyncPolicyHandler --> CatalogSoapClient
    HandleCursorCache --> SessionHandle
    HandleCursorCache --> CatalogCursor
    SessionHandleClient --> SessionHandle
    CatalogSoapClient --> CatalogResponse
```

### Sequence Diagram: Chained REST→SOAP Flow with Cache Cascade

```mermaid
sequenceDiagram
    participant Client
    participant Handler as CatalogSyncPolicyHandler
    participant Cache as HandleCursorCache
    participant REST as SessionHandleClient
    participant SOAP as CatalogSoapClient
    participant Provider as External Provider

    Client->>Handler: handleRequest()
    Handler->>Cache: getHandle(cacheKey)

    alt Cache Hit & Not Expired
        Cache-->>Handler: SessionHandle
        Note over Handler: Skip to Step 2
    else Cache Miss or Expired
        Cache-->>Handler: null
        Note over Handler,Cache: INV-CS-04: Parent expired triggers cascade
        Cache->>Cache: invalidateChildrenOf(cacheKey)
        Handler->>REST: fetchHandle()
        REST->>Provider: POST /session-handle/issue
        Provider-->>REST: JSON {handle, expires_in}
        REST-->>Handler: SessionHandle
        Handler->>Cache: putHandle(cacheKey, handle)
    end

    Handler->>SOAP: startCatalogSessionWithHandle(handle)
    SOAP->>Provider: SOAP startCatalogSessionWithHandle
    Provider-->>SOAP: SOAP Response
    SOAP->>SOAP: Parse responseCode, handle, locale, newAlert

    alt responseCode == 0
        SOAP-->>Handler: CatalogResponse (success)
        Note over Handler: INV-CS-02: Success condition
        Handler->>Handler: Create CatalogCursor with parentHandle
        Handler->>Cache: putCursor(cacheKey, cursor)
        Note over Cache: INV-CS-04: Child TTL < Parent TTL
        Handler-->>Client: Success
    else responseCode != 0
        SOAP-->>Handler: Exception (failure)
        Note over Handler: INV-X-02: Fault mapping
        Handler-->>Client: Failure
    end
```

---

## Invariant Catalog

All 12 invariants are encoded in this connector. The table below maps each invariant to its implementation location.

| **Invariant** | **Description** | **File Path** | **Method / Line** |
|---------------|-----------------|---------------|-------------------|
| **INV-CS-01** | Chained two-step call: REST handle fetch → SOAP startCatalogSessionWithHandle | `CatalogSyncPolicyHandler.java` | `handleRequest()` lines 68-96 |
| **INV-CS-02** | Response envelope success: `responseCode == 0` (exact field name) | `CatalogResponse.java` | `isSuccess()` line 73<br>`CatalogSoapClient.java` parse line 121 |
| **INV-CS-03** | Response envelope carries exact fields: `handle`, `locale`, `newAlert` | `CatalogResponse.java` | Fields lines 20-23<br>`catalog.xsd` elements |
| **INV-CS-04** | Parent-child TTL cascade: parent expiry invalidates all children immediately | `HandleCursorCache.java` | `getHandle()` lines 58-62<br>`invalidateChildrenOfInternal()` lines 133-138 |
| **INV-CS-05** | Hand-rolled in-memory cache: synchronized HashMap, no external lib | `HandleCursorCache.java` | Fields lines 32-33, all methods |
| **INV-X-01** | Policy handler reads timeout from WS-Policy XML via DOM parsing | `PolicyXmlReader.java` | `readTimeoutMillis()` lines 60-78<br>`CatalogSyncPolicyHandler.init()` line 41 |
| **INV-X-02** | Fault mapping rule declared in WS-Policy XML, enforced in Java | `catalog-sync.xml` | Lines 23-28<br>`CatalogSyncPolicyHandler.handleRequest()` line 91 |

---

## Legacy Smells Inventory

This connector exhibits legacy smells across **four dimensions**: Java language patterns, library choices, Akana-specific platform patterns, and API integration anti-patterns.

### Java Language Smells

| **Smell Tag** | **Category** | **Files Exhibiting** |
|---------------|--------------|----------------------|
| `Java8` | LANGUAGE | All `.java` files (source/target 1.8) |
| `raw-types` | LANGUAGE | `SessionHandle.java`, `CatalogCursor.java`, `CatalogResponse.java`, `HandleCursorCache.java`, `CatalogSoapClient.java` |
| `StringBuffer` | LANGUAGE | `SessionHandle.java`, `CatalogCursor.java`, `CatalogResponse.java`, `SessionHandleClient.java`, `CatalogSoapClient.java` |
| `manual-nulls` | LANGUAGE | All handlers and clients (no Optional) |
| `verbose-try-catch-finally` | LANGUAGE | `PolicyXmlReader.java`, `SessionHandleClient.java`, `CatalogSoapClient.java` |

### Library & Dependency Smells

| **Smell Tag** | **Category** | **Files Exhibiting** |
|---------------|--------------|----------------------|
| `httpclient-3.1` | LIBRARIES | `SessionHandleClient.java`, `CatalogSoapClient.java` (EOL 2007, no connection pooling) |
| `commons-logging` | LIBRARIES | `HandleCursorCache.java` (should use SLF4J) |
| `javax.xml.ws` | LIBRARIES | `CatalogSoapClient.java` (manual SOAP envelope construction) |
| `DOM-parsing` | LIBRARIES | `PolicyXmlReader.java`, `CatalogSoapClient.java` (verbose javax.xml.parsers) |
| `javax.*-never-jakarta` | LIBRARIES | All Java files (pre-Jakarta EE namespace) |

### Akana Platform & OSGi Smells

| **Smell Tag** | **Category** | **Files Exhibiting** |
|---------------|--------------|----------------------|
| `osgi-bundle-activator` | AKANA/PLATFORM | `BundleActivator.java` (manual service registration) |
| `fictional-policy-handler` | AKANA/PLATFORM | `PolicyHandler.java` (stub interface, not real Akana API) |
| `ws-policy-xml-config` | AKANA/PLATFORM | `catalog-sync.xml` (timeout, cache TTLs, fault mapping via DOM parsing) |
| `bundle-descriptor-wiring` | AKANA/PLATFORM | `bundle-descriptor.xml` (OSGi service registration) |
| `deployment-xml-scaffolding` | AKANA/PLATFORM | `deployment.xml` (Akana-specific deployment metadata) |

### API Integration Smells

| **Smell Tag** | **Category** | **Files Exhibiting** | **Why This Matters for API Transformation** |
|---------------|--------------|----------------------|---------------------------------------------|
| `rest-to-soap-chaining` | API-PATTERN | `CatalogSyncPolicyHandler.handleRequest()` lines 68-96 | **INV-CS-01**: Two-step orchestration (REST → extract handle → SOAP with handle). Breaking the chain breaks external provider contract. |
| `parent-child-cache-cascade` | API-PATTERN | `HandleCursorCache.getHandle()` lines 58-62, `invalidateChildrenOfInternal()` lines 133-138 | **INV-CS-04**: When parent session expires, ALL child cursors must be invalidated immediately (even if child TTL not elapsed). Missing this causes stale data served to API consumers. |
| `hand-rolled-synchronized-cache` | API-PATTERN | `HandleCursorCache.java` entire class | **INV-CS-05**: Manual HashMap with synchronized blocks. Replacement (e.g., Caffeine) must preserve cascade semantics. |
| `exact-field-name-contract` | API-PATTERN | `CatalogResponse.java` fields + `catalog.xsd` lines 31-35 | **INV-CS-02, INV-CS-03**: Response field names (`responseCode`, `handle`, `locale`, `newAlert`) are exact-match contract with provider SOAP API. Renaming breaks integration. |
| `success-condition-contract` | API-PATTERN | `CatalogResponse.isSuccess()` line 73 | **INV-CS-02**: `responseCode == 0` means success (provider-defined). Any other value is failure. Changing this logic breaks fault handling. |
| `soap-envelope-construction` | API-PATTERN | `CatalogSoapClient.buildSoapEnvelope()` lines 92-119 | Manual StringBuffer SOAP construction. Fragile to namespace/schema changes from provider. |
| `stringly-typed-soap-parsing` | API-PATTERN | `CatalogSoapClient.parseSoapResponse()` lines 144-175 | Uses `indexOf()` for XML field extraction. Fragile to provider SOAP response changes. |
| `java-enforces-xml-fault-rules` | API-PATTERN | `CatalogSyncPolicyHandler.handleRequest()` line 91 + `catalog-sync.xml` lines 23-28 | **INV-X-02**: Fault mapping declared in WS-Policy XML, enforced in Java. Contract dependency across artifacts. |
| `policy-xml-drives-cache-ttl` | API-PATTERN | `HandleCursorCache` constructor → `catalog-sync.xml` lines 21-22 | Cache TTL values driven by WS-Policy XML. Changing XML changes API session behavior. |
| `policy-xml-drives-timeout` | API-PATTERN | `PolicyXmlReader.readTimeoutMillis()` → `catalog-sync.xml` line 20 | **INV-X-01**: HTTP client timeout driven by WS-Policy XML. Changing XML changes API behavior. |
| `hardcoded-provider-endpoints` | API-PATTERN | `config.properties`, `SessionHandleClient.java`, `CatalogSoapClient.java` | Provider URLs hardcoded, no environment-based externalization. |
| `no-provider-contract-tests` | API-TESTING | Entire module | Zero tests validating integration contract with external provider (no mock REST/SOAP endpoints, no WireMock stubs). |
| `no-wsdl-contract-validation` | API-TESTING | Entire module | No tests ensuring Java SOAP construction matches WSDL schema (no JAX-WS proper binding, no JAXB validation). |
| `no-multi-artifact-validation` | API-TESTING | Entire module | No tests ensuring Java code honors contracts declared in XML/XSD (e.g., timeout value, field names, fault codes). |

### Code Quality & Testing Smells

| **Smell Tag** | **Category** | **Files Exhibiting** |
|---------------|--------------|----------------------|
| `hardcoded-endpoints` | PATTERNS | `config.properties`, `SessionHandleClient.java`, `CatalogSoapClient.java` |
| `synchronized-blocks` | PATTERNS | `HandleCursorCache.java` (hand-rolled concurrency, not Caffeine/Guava) |
| `System.out.println` | PATTERNS | 5 of 10 Java files (no SLF4J, no structured logging) |
| `NO-tests` | PATTERNS | **Zero test classes** (no JUnit, no Mockito, no integration tests) |

---

### Why These Smells Matter for ATX Demo

**Java-only refactoring tools** (OpenRewrite, SonarQube, IDEs) can fix:
- ✅ `StringBuffer` → `StringBuilder`
- ✅ Raw types → generics
- ✅ `synchronized HashMap` → `ConcurrentHashMap`

**But they CANNOT detect or preserve:**
- ❌ **REST→SOAP chaining is required** (INV-CS-01) — would not detect the handle dependency between calls
- ❌ **Parent expiry must cascade to children immediately** (INV-CS-04) — would replace HashMap with ConcurrentHashMap but miss cascade logic
- ❌ **Field names are exact-match contract** (INV-CS-03) — would allow renaming `newAlert` to `hasNewAlert`, breaking provider contract
- ❌ **responseCode == 0 is provider-defined success** (INV-CS-02) — would not validate fault mapping consistency
- ❌ **Cache TTL values flow from XML → Java** — would refactor PolicyXmlReader without tracing XML dependency
- ❌ **SOAP envelope structure matches WSDL** — would not validate manual StringBuffer construction against schema

**ATX's value**: Comprehends **multi-protocol API orchestration patterns** (REST ↔ SOAP) and **multi-artifact contracts** (Java ↔ XML ↔ WSDL ↔ XSD), preserving them during modernization.

---

## Build Instructions

**Prerequisites:**
- Java 8+ (tested with OpenJDK 25)
- Maven 3.x

**Compile:**
```bash
export JAVA_HOME=/opt/homebrew/Cellar/openjdk/25.0.2/libexec/openjdk.jdk/Contents/Home
mvn -q -DskipTests -pl catalog-sync-connector compile
```

**Expected Output:**
- Compiled classes in `target/classes/`
- No test execution (tests intentionally omitted)

**Note:** OSGi core dependency is `provided` scope — bundle expects OSGi framework at runtime.

---

## ATX Showcase Hints

When demonstrating this connector with ATX, highlight these aspects during comprehension:

### 1. **Chained Call Pattern (INV-CS-01)**
Point ATX at `CatalogSyncPolicyHandler.handleRequest()` lines 68-96. Ask ATX to:
- Identify the two-step orchestration
- Trace the handle from step 1 (REST) to step 2 (SOAP)
- Explain why the steps are sequenced this way

### 2. **Cache Cascade Logic (INV-CS-04, INV-CS-05)**
Point ATX at `HandleCursorCache.java`. Ask ATX to:
- Explain the parent-child relationship between `SessionHandle` and `CatalogCursor`
- Trace what happens when a parent expires (lines 58-62)
- Identify the cascade invalidation call (`invalidateChildrenOfInternal`)
- Recommend modern alternatives (e.g., Caffeine, Redis with key expiration events)

### 3. **Response Envelope Parsing (INV-CS-02, INV-CS-03)**
Point ATX at `CatalogSoapClient.parseSoapResponse()` lines 144-182. Ask ATX to:
- Identify the success condition (`responseCode == 0`)
- List the exact field names extracted from XML
- Cross-reference with `catalog.xsd` to verify contract compliance

### 4. **Policy-Driven Configuration (INV-X-01)**
Point ATX at `PolicyXmlReader.java` and `catalog-sync.xml`. Ask ATX to:
- Explain how timeout values flow from XML → Java
- Identify the DOM parsing pattern
- Suggest modern config approaches (Spring Boot YAML, environment variables)

### 5. **Legacy Technical Debt**
Point ATX at `SessionHandleClient.java` lines 79-107 (crude JSON parsing with `indexOf`). Ask ATX to:
- Identify the "stringly-typed" parsing smell
- Recommend Jackson or Gson
- Suggest error handling improvements

### 6. **Modernization Opportunity**
After comprehension, ask ATX to generate a modernization plan:
- Replace hand-rolled cache with Caffeine
- Replace HttpClient 3.1 with Spring WebClient or OkHttp
- Replace DOM parsing with Jackson for JSON, JAXB for SOAP
- Replace hardcoded endpoints with Spring `@ConfigurationProperties`
- Add unit tests with JUnit 5 + Mockito

---

## File Manifest

```
catalog-sync-connector/
├── pom.xml
├── README.md (this file)
└── src/main/
    ├── java/com/
    │   ├── akana/policy/
    │   │   └── PolicyHandler.java          # Fictional Akana stub
    │   └── lg/akana/catalog/
    │       ├── BundleActivator.java         # OSGi lifecycle
    │       ├── CatalogSyncPolicyHandler.java # Main orchestrator
    │       ├── cache/
    │       │   └── HandleCursorCache.java   # INV-CS-04, INV-CS-05
    │       ├── client/
    │       │   ├── SessionHandleClient.java # REST client (step 1)
    │       │   └── CatalogSoapClient.java   # SOAP client (step 2)
    │       ├── model/
    │       │   ├── SessionHandle.java       # Parent cache entry
    │       │   ├── CatalogCursor.java       # Child cache entry
    │       │   └── CatalogResponse.java     # Response envelope
    │       └── util/
    │           └── PolicyXmlReader.java     # INV-X-01
    └── resources/
        ├── META-INF/MANIFEST.MF
        ├── akana/
        │   ├── bundle-descriptor.xml
        │   ├── deployment.xml
        │   ├── policy/catalog-sync.xml      # WS-Policy (INV-X-01, INV-X-02)
        │   └── service/
        │       ├── catalog.wsdl
        │       └── catalog.xsd              # INV-CS-02, INV-CS-03
        └── config.properties
```

---

**End of README**
