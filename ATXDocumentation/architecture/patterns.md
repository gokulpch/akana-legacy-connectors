# Architectural and Design Patterns

> **Back to**: [README](../README.md) · [System Overview](system-overview.md) · **Related**: [Business Logic](../behavior/business-logic.md) · [Workflows](../behavior/workflows.md)

---

## 1. OSGi Bundle Pattern

Both connectors are packaged as OSGi bundles with explicit lifecycle management:
- `MANIFEST.MF` declares `Bundle-Activator`, `Import-Package`, `Export-Package`
- `BundleActivator` implements `org.osgi.framework.BundleActivator` (`start`/`stop`)
- `bundle-descriptor.xml` maps service interface (`PolicyHandler`) to implementation class
- Each bundle is self-contained with its own classpath and dependencies

**Implication**: Any modernization must preserve the OSGi service registration chain or replace it with an equivalent container model (e.g., Spring Boot, CDI).

---

## 2. Policy Handler Pattern (Akana-Specific)

Both connectors extend `com.akana.policy.PolicyHandler`, a fictional Akana platform base class:
- **Contract**: `handleRequest(Object request, Object response)` — main entry point
- **Lifecycle**: `init()` at startup, `destroy()` at shutdown
- **Configuration**: `PolicyXmlReader` reads WS-Policy XML via DOM at `init()` time

**Implication**: The `PolicyHandler` abstraction is the primary extension point. Modernization must preserve or replace this contract.

---

## 3. Chained REST → SOAP Call Pattern (catalog-sync)

The catalog-sync connector implements a two-step chained call:
1. **Step 1 (REST)**: POST form-urlencoded to `session-handle/issue` → obtain `SessionHandle`
2. **Step 2 (SOAP)**: POST XML envelope to `catalog/soap` with handle from Step 1 → obtain `CatalogResponse`

**Key characteristics**:
- Output of Step 1 becomes input to Step 2
- Both steps use the same HTTP client library (Apache HttpClient 3.1)
- Failure in either step aborts the entire operation

**Invariant**: INV-CS-01 — the two-step chain must be preserved; the handle from REST must be passed to SOAP verbatim.

---

## 4. Dual Request Shape Pattern (provider-fetch)

The provider-fetch connector supports two HTTP verb shapes for the same logical operation:
- **Shape A (PUT)**: Query parameters — `/v1/data/fetch?account=X&region=Y&brandID=Z`
- **Shape B (POST)**: JSON body — `{"account":"X","region":"Y","brandID":"Z"}`

Selection is driven by `fetch.preferred.verb` in `config.properties` (default: `PUT`).

**Invariant**: INV-PF-01 — both shapes must remain available; the response shape is identical regardless of verb.

---

## 5. Parent-Child Cache Cascade Pattern (catalog-sync)

The `HandleCursorCache` implements a hierarchical cache:
- **Parent**: `SessionHandle` with parent TTL (3600s from policy XML)
- **Children**: `CatalogCursor` objects with child TTL (900s from policy XML)
- **Cascade rule**: When a parent handle expires or is evicted, ALL child cursors are invalidated immediately, even if their individual TTL has not elapsed

**Implementation**: Two synchronized `HashMap` maps — `handles` and `cursorsByParent`. Cascade is triggered on `getHandle()` when `handle.isExpired()` returns true, or explicitly via `invalidateChildrenOf()`.

**Invariants**:
- INV-CS-04: child TTL < parent TTL for cascade correctness
- INV-CS-05: hand-rolled synchronized `HashMap` cache (no external lib)

---

## 6. Rolling-Window IP Quota Pattern (provider-fetch)

The `IpBoundQuotaCache` implements IP-based rate limiting:
- Each IP address has a `Deque<Long>` of fetch timestamps
- **Pruning**: timestamps older than 24 hours are removed (rolling window, NOT calendar day)
- **Check**: if remaining count >= max (default 24), request is rejected
- **Acquire**: on success, current timestamp is added to deque

**Invariants**:
- INV-PF-02: max N fetches per IP per 24h window
- INV-PF-03: rolling window (prune by elapsed time, not calendar day boundary)

---

## 7. WS-Policy Configuration via DOM Pattern

Both connectors read runtime configuration from WS-Policy XML files at startup:
- `PolicyXmlReader` loads XML from classpath via `DocumentBuilderFactory` + `DocumentBuilder`
- Elements are located by namespace-aware tag name (`getElementsByTagNameNS`)
- Attributes are extracted via `getAttribute()`

**Configuration elements**:

| Policy File | XML Element | Attribute(s) | Java Reader Method | Default |
|-------------|------------|--------------|-------------------|---------|
| catalog-sync.xml | `lg:timeout` | `millis` | `readTimeoutMillis()` | 30000 |
| catalog-sync.xml | `lg:cacheTtl` | `parentSeconds`, `childSeconds` | `readParentTtlSeconds()`, `readChildTtlSeconds()` | 3600, 900 |
| provider-fetch.xml | `lg:timeout` | `millis` | `readTimeoutMillis()` | 30000 |
| provider-fetch.xml | `lg:rateLimit` | `perIpPer24h` | `readRateLimitPerIp()` | 24 |

**Anti-patterns observed**: retry configuration (`lg:retry`), endpoint placeholders (`lg:endpoints`), and fault mapping rules (`lg:faultMapping`) are declared in XML but NOT read by any Java code. This is a cross-layer gap.

---

## 8. Fault Mapping Pattern

Both WS-Policy XML files declare fault mapping rules:
```xml
<lg:faultMapping>
    <lg:rule providerCode="0" outcome="success"/>
    <lg:rule default="true" outcome="failure"/>
</lg:faultMapping>
```

However, the Java code implements this logic directly rather than reading it from XML:
- **catalog-sync**: `CatalogResponse.isSuccess()` → `responseCode == 0` (hardcoded in Java)
- **provider-fetch**: no explicit `responseCode` check; quota exhaustion maps to exception

**Invariant**: INV-X-02 — fault mapping must be consistent between XML declaration and Java implementation.

---

## Anti-Patterns Identified

| Anti-Pattern | Location | Impact |
|-------------|----------|--------|
| System.out.println logging | All classes | No structured logging, no log levels, potential data leakage |
| Hand-rolled JSON parsing | SessionHandleClient, LegacyFetchClient | Fragile, no error recovery, breaks on format changes |
| StringBuffer (not StringBuilder) | CatalogSoapClient, LegacyFetchClient, all model toString() | Unnecessary synchronization overhead |
| Raw types (HashMap without generics) | HandleCursorCache, IpBoundQuotaCache | Type safety lost, requires casts |
| Duplicated PolicyHandler stub | Both modules | Same class in different source trees — classpath risk |
| Duplicated PolicyXmlReader pattern | Both modules | Copy-paste code with module-specific differences |
| Configuration gap | Both WS-Policy XML files | Retry/endpoint/faultMapping XML declared but not read by Java |
