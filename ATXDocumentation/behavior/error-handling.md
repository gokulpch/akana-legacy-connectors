> ⚠️ **Early Access**: Behavior documentation is in early access. Please review critically.

# Error Handling — Exception Patterns and Recovery

> **Back to**: [README](../README.md) · **Related**: [Decision Logic](decision-logic.md) · [Business Logic](business-logic.md) · [Security Patterns](../analysis/security-patterns.md)

---

## Pattern Summary

| Pattern | Occurrences | Classes |
|---------|------------|---------|
| Verbose try/catch/finally | 12+ | All client/handler/reader classes |
| System.out.println audit logging | 50+ | All classes |
| Swallowed exceptions (catch → ignore) | 6 | Stream close blocks in clients/readers |
| Null returns on error | 4 | PolicyXmlReader, IsoExpiryParser |
| Exception rethrow after logging | 5 | Handlers, clients |
| Fail-safe defaults | 6 | PolicyXmlReader methods, IsoExpiryParser |

---

## catalog-sync-connector

### CatalogSyncPolicyHandler.handleRequest()
```
try {
    // ... main business logic ...
} catch (Exception e) {
    System.out.println("[AUDIT] ERROR in handleRequest: " + e.getMessage());
    e.printStackTrace();    // Stack trace to stdout
    throw e;                // Rethrow to caller
}
```
- **Pattern**: Catch-all `Exception`, log to stdout, print stack trace, rethrow
- **Risk**: `e.getMessage()` may contain internal details (handle values, endpoint URLs)
- **Recovery**: None — exception propagates to gateway framework

### SessionHandleClient.fetchHandle()
```
} finally {
    if (responseStream != null) {
        try { responseStream.close(); } catch (IOException e) { /* ignore */ }
    }
    if (post != null) { post.releaseConnection(); }
}
```
- **Pattern**: Manual resource cleanup in finally block (no try-with-resources)
- **Swallowed exception**: Stream close IOException is silently ignored
- **Connection release**: `post.releaseConnection()` called in finally — correct but verbose

### SessionHandleClient.loadConfiguration()
- **Pattern**: If `config.properties` not found, falls back to hardcoded defaults silently
- **Recovery**: Hardcoded endpoint `http://provider.example.acme/...`

### CatalogSoapClient.startCatalogSessionWithHandle()
- Same try/catch/finally pattern as `fetchHandle()`
- Additional: `ByteArrayInputStream.close()` in `parseSoapResponse()` — also swallowed

### CatalogSoapClient.loadConfiguration()
- Same pattern as `SessionHandleClient.loadConfiguration()`

### PolicyXmlReader (catalog-sync)
- **Pattern**: If XML not found or parse fails, all reader methods return hardcoded defaults
- **`loadPolicyDocument()`**: Exception → `System.out.println` + `e.printStackTrace()`, `policyDoc` remains null
- **`readTimeoutMillis()`**: NumberFormatException or missing element → returns 30000
- **`readParentTtlSeconds()`**: Returns 3600 on failure
- **`readChildTtlSeconds()`**: Returns 900 on failure
- **Stream close**: Swallowed in finally block

### HandleCursorCache
- **No exception handling** — all operations are protected by null checks, not try/catch
- **Null guards**: Every public method returns early on null input

---

## provider-fetch-connector

### FetchPolicyHandler.handleRequest()
- Same pattern as `CatalogSyncPolicyHandler` — catch-all, log, rethrow
- **Specific errors logged**: "Rate limit exceeded for IP: ..." (quota exhaustion)

### FetchPolicyHandler.loadPreferredVerb()
```
} catch (Exception e) {
    System.out.println("[FetchPolicyHandler] ERROR loading preferred verb: " + e.getMessage());
    this.preferredVerb = "PUT";   // Fail-safe default
}
```
- **Pattern**: Exception → log → set default value → continue (no rethrow)

### LegacyFetchClient.fetchViaPut() / fetchViaPost()
- Same verbose try/catch/finally as catalog-sync clients
- **Connection cleanup**: `responseStream.close()` + `put/post.releaseConnection()` in finally

### LegacyFetchClient.loadConfiguration()
- Same hardcoded-default fallback pattern

### IsoExpiryParser.parseExpiryTimestamp()
```
try {
    SimpleDateFormat sdf = new SimpleDateFormat(ISO_FORMAT);
    return sdf.parse(isoTimestamp);
} catch (Exception e) {
    System.out.println("[IsoExpiryParser] ERROR parsing timestamp: " + isoTimestamp + " - " + e.getMessage());
    return null;   // Swallow and return null
}
```
- **Pattern**: Catch-all → log input + error message → return null
- **Risk**: Logs the raw timestamp value (may contain unexpected data)
- **Caller contract**: `isExpired()` treats null as expired (fail-safe)

### IsoExpiryParser.isExpired()
- **Fail-safe**: If parse returns null, returns `true` (assume expired)
- **Correct behavior**: Prevents serving stale data when parser fails

### PolicyXmlReader (provider-fetch)
- Same patterns as catalog-sync `PolicyXmlReader`
- Default timeout: 30000, default rate limit: 24

### IpBoundQuotaCache
- **No exception handling** — relies on null checks
- **Null guards**: `tryAcquire()` returns false on null/empty IP

---

## Error Handling Anti-Patterns

| Anti-Pattern | Impact | Remediation |
|-------------|--------|-------------|
| `System.out.println` for all logging | No log levels, no structured output, can't route to log aggregators | Replace with SLF4J + Logback or Log4j2 |
| `e.printStackTrace()` to stdout | Stack traces mixed with audit logs, no timestamp | Use logger.error("message", e) |
| Swallowed IOException in stream close | Potential resource leaks go undetected | Use try-with-resources (Java 7+) |
| Catch-all `Exception` | Catches RuntimeExceptions unintentionally | Catch specific exception types |
| Logging sensitive data | Handle values, endpoint URLs logged in plain text | Redact or mask sensitive fields |
| No structured error codes | Error messages are free-text strings | Define error code enum/constants |
| No retry on transient failures | XML declares `lg:retry maxAttempts="3"` but Java never reads it | Implement retry logic reading from XML |
