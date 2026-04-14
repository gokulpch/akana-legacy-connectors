# Maintenance Burden

> **Back to**: [README](../README.md) · [Technical Debt Report](../technical-debt-report.md) · **Related**: [Summary](summary.md) · [Remediation Plan](remediation-plan.md)

---

## High-Burden Areas

### 1. Zero Test Coverage
- **Impact**: Any change risks breaking the 12 business invariants with no safety net
- **Scope**: Entire codebase — no `src/test/` directories, no test dependencies (JUnit, Mockito, etc.)
- **Burden**: Every modification requires manual integration testing against live (or mocked) external providers
- **Risk areas**: Cache cascade logic (INV-CS-04), rolling window quota (INV-PF-03), ISO parsing bug (INV-PF-04), SOAP field extraction (INV-CS-02/03)

### 2. Cross-Layer Configuration
- **Impact**: Configuration is split across three layers (WS-Policy XML, config.properties, hardcoded defaults) with no single source of truth
- **Scope**: Both connectors — 3 config files + 2 PolicyXmlReader classes + hardcoded defaults in 4 client/handler classes
- **Burden**: Changing a timeout or endpoint requires checking all three layers; XML declares values that Java doesn't read (retry, endpoints, fault mapping)
- **Gap details**: See [Cross-Layer Wiring](../specialized/cross-layer-wiring.md)

### 3. Hand-Rolled Caching
- **Impact**: Two custom cache implementations (`HandleCursorCache`, `IpBoundQuotaCache`) using raw `HashMap` with `synchronized` blocks
- **Scope**: ~320 lines of cache code across both modules
- **Burden**: No eviction policies, no metrics, no distributed support, manual lock management, potential deadlock if lock ordering changes
- **Specific risks**:
  - `HandleCursorCache`: nested `synchronized` blocks (handles → cursorsByParent) — lock ordering must be preserved
  - `IpBoundQuotaCache`: `Deque<Long>` timestamps grow unbounded within the 24h window

### 4. System.out.println Logging
- **Impact**: 50+ `System.out.println` calls across all classes — no log levels, no timestamps, no structured output
- **Scope**: Every class in both modules
- **Burden**: Cannot filter by log level, cannot route to log aggregators, cannot search/alert on specific patterns, logs may contain sensitive data (handles, endpoint URLs, credentials)
- **Examples**:
  - `[AUDIT] Session handle fetched: <raw handle value>`
  - `[AUDIT] ERROR in handleRequest: <full exception message>`
  - `[CatalogSoapClient] Loaded SOAP endpoint: <full URL>`

### 5. Crude JSON Parsing
- **Impact**: Both connectors parse JSON responses using `indexOf` / `substring` string operations
- **Scope**: `SessionHandleClient.fetchHandle()`, `LegacyFetchClient.parseResponse()`
- **Burden**: Extremely fragile — breaks on whitespace changes, field ordering, nested objects, escaped characters, multi-line values
- **Risk**: Any change to provider response format will silently extract wrong data or return null

### 6. Verbose Try/Catch/Finally Patterns
- **Impact**: ~12 try/catch/finally blocks with manual stream/connection cleanup
- **Scope**: All client classes, all PolicyXmlReader classes
- **Burden**: Each block follows the same pattern (try → business logic, catch → log + rethrow, finally → close stream + release connection). No try-with-resources. Average 8-10 lines of boilerplate per block.
- **Error prone**: Stream close exceptions are silently swallowed in every finally block

### 7. Duplicated Code
- **Impact**: Several classes are duplicated (or near-duplicated) across modules
- **Scope**:
  - `PolicyHandler` abstract class — identical in both modules, different source paths
  - `PolicyXmlReader` — same structure, different namespaces/methods
  - `BundleActivator` — identical pattern, different handler class
- **Burden**: Bug fixes or improvements must be applied in two places

---

## Maintenance Effort by Component

| Component | Maintenance Burden | Primary Concern |
|-----------|-------------------|-----------------|
| `HandleCursorCache` | High | Nested synchronized blocks, no tests, cascade logic |
| `IpBoundQuotaCache` | High | Rolling window correctness, Jedis dead code, no tests |
| `CatalogSoapClient` | High | SOAP envelope construction, DOM parsing, byte-by-byte I/O |
| `LegacyFetchClient` | Medium | Dual shapes, crude JSON parsing |
| `SessionHandleClient` | Medium | Crude JSON parsing, manual resource cleanup |
| `IsoExpiryParser` | Medium | Known bug, SimpleDateFormat thread-safety |
| Both PolicyXmlReaders | Medium | Cross-layer consistency with XML, hardcoded defaults |
| Both BundleActivators | Low | Simple lifecycle, but System.out.println logging |
| Model classes | Low | Simple POJOs, but raw types and StringBuffer |
