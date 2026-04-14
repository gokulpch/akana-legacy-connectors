# Interfaces — All Public APIs

> **Back to**: [README](../README.md) · **Related**: [Program Structure](program-structure.md) · [Data Models](data-models.md) · [API Reference](api-reference.md)

---

## PolicyHandler Contract (Akana Base Class)

```java
public abstract class PolicyHandler {
    public abstract void handleRequest(Object request, Object response) throws Exception;
    public void init() throws Exception { }   // default no-op
    public void destroy() { }                  // default no-op
}
```

- **Package**: `com.akana.policy` (both modules)
- **Implementors**: `CatalogSyncPolicyHandler`, `FetchPolicyHandler`
- **Note**: This is a fictional stub — real Akana platform provides this class

---

## CatalogSyncPolicyHandler API

| Method | Signature | Description |
|--------|-----------|-------------|
| `init()` | `public void init() throws Exception` | Reads policy XML (INV-X-01), validates TTL cascade, initializes cache + clients |
| `handleRequest()` | `public void handleRequest(Object request, Object response) throws Exception` | Orchestrates chained REST→SOAP call (INV-CS-01), validates response (INV-CS-02/03), manages cache (INV-CS-04) |
| `destroy()` | `public void destroy()` | Clears cache, calls super.destroy() |

## FetchPolicyHandler API

| Method | Signature | Description |
|--------|-----------|-------------|
| `init()` | `public void init() throws Exception` | Reads policy XML (INV-X-01), loads preferred verb, initializes quota cache + fetch client |
| `handleRequest()` | `public void handleRequest(Object request, Object response) throws Exception` | Enforces quota (INV-PF-02/03), checks cache, selects PUT/POST shape (INV-PF-01) |
| `destroy()` | `public void destroy()` | Calls super.destroy() |

---

## Cache APIs

### HandleCursorCache

| Method | Signature | Description |
|--------|-----------|-------------|
| `putHandle()` | `public void putHandle(String key, SessionHandle handle)` | Store session handle |
| `getHandle()` | `public SessionHandle getHandle(String key)` | Retrieve handle; cascade-invalidates on expiry (INV-CS-04) |
| `putCursor()` | `public void putCursor(String parentKey, CatalogCursor cursor)` | Store child cursor under parent |
| `getCursor()` | `public CatalogCursor getCursor(String parentKey, String cursorId)` | Retrieve cursor by parent + ID; checks expiry |
| `invalidateChildrenOf()` | `public void invalidateChildrenOf(String parentKey)` | Explicit cascade invalidation |
| `clear()` | `public void clear()` | Clear all data |

### IpBoundQuotaCache

| Method | Signature | Description |
|--------|-----------|-------------|
| `tryAcquire()` | `public boolean tryAcquire(String ip)` | Check + acquire quota slot (INV-PF-02/03 rolling window) |
| `recordFetch()` | `public void recordFetch(String ip, FetchResponse response)` | Cache successful response |
| `get()` | `public FetchResponse get(String ip)` | Retrieve cached response; checks ISO expiry (INV-PF-04) |

---

## Client APIs

### SessionHandleClient

| Method | Signature | Description |
|--------|-----------|-------------|
| `fetchHandle()` | `public SessionHandle fetchHandle() throws Exception` | REST POST form-urlencoded → provider → returns SessionHandle (INV-CS-01 step 1) |

### CatalogSoapClient

| Method | Signature | Description |
|--------|-----------|-------------|
| `startCatalogSessionWithHandle()` | `public CatalogResponse startCatalogSessionWithHandle(String handle) throws Exception` | SOAP POST XML → provider → returns CatalogResponse (INV-CS-01 step 2, INV-CS-02/03) |

### LegacyFetchClient

| Method | Signature | Description |
|--------|-----------|-------------|
| `fetchViaPut()` | `public FetchResponse fetchViaPut(FetchRequest request) throws Exception` | PUT with query params → provider (INV-PF-01 Shape A) |
| `fetchViaPost()` | `public FetchResponse fetchViaPost(FetchRequest request) throws Exception` | POST with JSON body → provider (INV-PF-01 Shape B) |

---

## Utility APIs

### PolicyXmlReader (catalog-sync)

| Method | Signature | Default |
|--------|-----------|---------|
| `readTimeoutMillis()` | `public int readTimeoutMillis()` | 30000 |
| `readParentTtlSeconds()` | `public long readParentTtlSeconds()` | 3600 |
| `readChildTtlSeconds()` | `public long readChildTtlSeconds()` | 900 |

### PolicyXmlReader (provider-fetch)

| Method | Signature | Default |
|--------|-----------|---------|
| `readTimeoutMillis()` | `public int readTimeoutMillis()` | 30000 |
| `readRateLimitPerIp()` | `public int readRateLimitPerIp()` | 24 |

### IsoExpiryParser (static)

| Method | Signature | Description |
|--------|-----------|-------------|
| `parseExpiryTimestamp()` | `public static Date parseExpiryTimestamp(String isoTimestamp)` | Parse ISO-8601 → Date; returns null on failure (INV-PF-04 KNOWN BUG) |
| `isExpired()` | `public static boolean isExpired(String isoTimestamp)` | True if expired or unparseable (fail-safe) |
