# Complexity Analysis

> **Back to**: [README](../README.md) · **Related**: [Code Metrics](code-metrics.md) · [Maintenance Burden](../technical-debt/maintenance-burden.md)

---

## Cyclomatic Complexity Indicators

### High Complexity (estimated CC > 5)

| Class | Method | Estimated CC | Drivers |
|-------|--------|-------------|---------|
| `CatalogSyncPolicyHandler` | `handleRequest()` | ~8 | Cache check, null check, success check, field validation, cursor check, try/catch |
| `HandleCursorCache` | `getHandle()` | ~4 | Null check, expiry check, cascade |
| `HandleCursorCache` | `getCursor()` | ~5 | Null check, list iteration, ID match, expiry check |
| `CatalogSoapClient` | `startCatalogSessionWithHandle()` | ~5 | HTTP call, status check, response parse, success check, try/catch/finally |
| `CatalogSoapClient` | `parseSoapResponse()` | ~4 | DOM navigation, null checks for each field, try/finally |
| `SessionHandleClient` | `fetchHandle()` | ~6 | HTTP call, status check, line-by-line parsing, handle null check, try/catch/finally |
| `FetchPolicyHandler` | `handleRequest()` | ~7 | Quota check, cache check, verb selection, try/catch |
| `IpBoundQuotaCache` | `tryAcquire()` | ~5 | Null check, deque create, timestamp prune loop, size check |
| `LegacyFetchClient` | `fetchViaPut()` | ~4 | HTTP call, status check, try/catch/finally |
| `LegacyFetchClient` | `fetchViaPost()` | ~4 | HTTP call, status check, try/catch/finally |
| `LegacyFetchClient` | `parseResponse()` | ~5 | Line-by-line loop, field detection, substring extraction |

### Low Complexity (estimated CC ≤ 3)

| Class | Method | Estimated CC |
|-------|--------|-------------|
| `BundleActivator` (both) | `start()`, `stop()` | 2 |
| All model classes | getters/setters | 1 |
| `SessionHandle` / `CatalogCursor` | `isExpired()` | 1 |
| `CatalogResponse` | `isSuccess()` | 1 |
| `IsoExpiryParser` | `isExpired()` | 2 |
| `IsoExpiryParser` | `parseExpiryTimestamp()` | 3 |
| All `PolicyXmlReader` methods | `readTimeoutMillis()`, etc. | 3 |

---

## Cognitive Complexity Concerns

### 1. Nested Synchronization (HandleCursorCache)
```java
public void invalidateChildrenOf(String parentKey) {
    synchronized (handles) {           // Lock 1
        synchronized (cursorsByParent) { // Lock 2 (nested)
            handles.remove(parentKey);
            invalidateChildrenOfInternal(parentKey);
        }
    }
}
```
- **Risk**: Deadlock if another code path acquires locks in reverse order
- **Observed**: Lock ordering is consistent (handles → cursorsByParent), but fragile

### 2. Verbose Stream Handling
Every client method follows a 30+ line pattern:
```java
InputStream is = null;
try {
    // ... open stream ...
    // ... use stream ...
} catch (Exception e) {
    // ... log error ...
    throw e;
} finally {
    if (is != null) {
        try { is.close(); } catch (IOException e) { /* ignore */ }
    }
    if (post != null) { post.releaseConnection(); }
}
```
- **Cognitive overhead**: Developers must mentally separate business logic from resource management
- **Modernization**: try-with-resources eliminates this pattern entirely

### 3. String-Based JSON Parsing
```java
if (line.indexOf("\"handle\"") >= 0) {
    int start = line.indexOf(":") + 1;
    int end = line.lastIndexOf("\"");
    if (start > 0 && end > start) {
        handle = line.substring(start, end).trim();
        handle = handle.replace("\"", "");
    }
}
```
- **Cognitive overhead**: Requires understanding of exact JSON format to trace parsing logic
- **Fragility**: Breaks on nested objects, escaped quotes, multi-value lines

### 4. Cross-Layer Mental Model
Understanding any single feature requires tracing across:
1. WS-Policy XML (configuration values)
2. PolicyXmlReader (DOM parsing code)
3. config.properties (endpoint/credential values)
4. Handler class (orchestration logic)
5. Client class (HTTP call construction)
6. Model class (response structure)
7. XSD/WSDL (wire contract)

This 7-layer mental model is the highest cognitive complexity factor in the codebase.

---

## Complexity Distribution

| Complexity Level | Classes | % of Total |
|-----------------|---------|-----------|
| Low (CC ≤ 3) | 11 (models, stubs, parsers) | 58% |
| Medium (CC 4-6) | 6 (clients, caches, readers) | 32% |
| High (CC > 6) | 2 (handlers) | 10% |
