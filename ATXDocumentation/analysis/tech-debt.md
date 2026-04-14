# Technical Debt Assessment — Code-Level Details

> **Back to**: [README](../README.md) · **Related**: [Technical Debt Report](../technical-debt-report.md) · [Summary](../technical-debt/summary.md) · [Outdated Components](../technical-debt/outdated-components.md)

---

This document provides code-level details and specific file/line references for all technical debt items identified in the [Technical Debt Report](../technical-debt-report.md).

---

## Java 8 Idioms (per file)

### Raw Types
| File | Line(s) | Code |
|------|---------|------|
| `HandleCursorCache.java` | ~33-34 | `private final Map handles = new HashMap()` / `private final Map cursorsByParent = new HashMap()` |
| `IpBoundQuotaCache.java` | ~28-31 | `private final Map quotaStore = new HashMap()` / `private final Map responseCache = new HashMap()` |
| `CatalogResponse.java` | ~29 | `private List items` (raw List) |
| `FetchResponse.java` | ~18 | `private Map payload` (raw Map) |

### StringBuffer (should be StringBuilder)
| File | Line(s) | Context |
|------|---------|---------|
| `CatalogSoapClient.java` | ~73-85 | SOAP envelope construction |
| `SessionHandleClient.java` | ~73-74 | Form body construction |
| `LegacyFetchClient.java` | ~73-77 | URL query param construction (fetchViaPut) |
| `LegacyFetchClient.java` | ~115-121 | JSON body construction (fetchViaPost) |
| `CatalogCursor.java` | ~82 | `toString()` |
| `CatalogResponse.java` | ~86 | `toString()` |
| `SessionHandle.java` | ~56 | `toString()` |
| `FetchRequest.java` | ~49 | `toString()` |
| `FetchResponse.java` | ~48 | `toString()` |

### Deprecated Constructors (Java 9+)
| File | Line | Code |
|------|------|------|
| `IpBoundQuotaCache.java` | ~79 | `timestamps.add(new Long(now))` |
| `CatalogSoapClient.java` | ~125 | `byteList.add(new Byte(buffer[i]))` |

### SimpleDateFormat (not thread-safe, no java.time)
| File | Line | Code |
|------|------|------|
| `IsoExpiryParser.java` | ~29 | `private static final String ISO_FORMAT = "yyyy-MM-dd'T'HH:mm:ss.SSSZ"` |
| `IsoExpiryParser.java` | ~42 | `SimpleDateFormat sdf = new SimpleDateFormat(ISO_FORMAT)` |

### Manual Null Checks (no Optional)
| File | Pattern |
|------|---------|
| `HandleCursorCache.java` | `if (key == null)` / `if (handle == null)` / `if (cursorList == null)` |
| `IpBoundQuotaCache.java` | `if (ip == null || ip.length() == 0)` / `if (response == null)` |
| `CatalogSyncPolicyHandler.java` | `if (handle == null)` / `if (catalogResponse.getHandle() == null)` |
| All client classes | `if (is == null)` in `loadConfiguration()` |

### Verbose Try/Catch/Finally (no try-with-resources)
| File | Method | Lines of Boilerplate |
|------|--------|---------------------|
| `SessionHandleClient.java` | `loadConfiguration()` | ~10 |
| `SessionHandleClient.java` | `fetchHandle()` | ~12 |
| `CatalogSoapClient.java` | `loadConfiguration()` | ~10 |
| `CatalogSoapClient.java` | `startCatalogSessionWithHandle()` | ~12 |
| `CatalogSoapClient.java` | `parseSoapResponse()` | ~8 |
| `LegacyFetchClient.java` | `loadConfiguration()` | ~10 |
| `LegacyFetchClient.java` | `fetchViaPut()` | ~12 |
| `LegacyFetchClient.java` | `fetchViaPost()` | ~12 |
| Both `PolicyXmlReader` | `loadPolicyDocument()` | ~8 each |
| `FetchPolicyHandler.java` | `loadPreferredVerb()` | ~8 |

**Total boilerplate estimate**: ~110 lines of try/catch/finally that could be replaced with try-with-resources

---

## System.out.println Inventory

| File | Count | Examples |
|------|-------|---------|
| `BundleActivator.java` (catalog) | 7 | Banner, lifecycle messages |
| `CatalogSyncPolicyHandler.java` | 12 | Init config, audit, errors |
| `HandleCursorCache.java` | 0 | Uses commons-logging instead |
| `CatalogSoapClient.java` | 5 | Config load, audit, errors |
| `SessionHandleClient.java` | 5 | Config load, audit, errors |
| `PolicyXmlReader.java` (catalog) | 5 | XML load, errors, defaults |
| `BundleActivator.java` (fetch) | 7 | Banner, lifecycle messages |
| `FetchPolicyHandler.java` | 10 | Init config, audit, verb selection, errors |
| `IpBoundQuotaCache.java` | 5 | Init, quota acquire/exhaust, cache |
| `IsoExpiryParser.java` | 1 | Parse error |
| `LegacyFetchClient.java` | 6 | Config load, audit, errors |
| `PolicyXmlReader.java` (fetch) | 4 | XML load, errors, defaults |
| **Total** | **~67** | |

---

## Byte-by-Byte I/O (CatalogSoapClient)

```java
// CatalogSoapClient.readAllBytes() — extremely inefficient
List byteList = new ArrayList();
while ((bytesRead = is.read(buffer)) != -1) {
    for (int i = 0; i < bytesRead; i++) {
        byteList.add(new Byte(buffer[i]));  // autoboxing per byte!
    }
}
byte[] result = new byte[byteList.size()];
for (int i = 0; i < byteList.size(); i++) {
    result[i] = ((Byte) byteList.get(i)).byteValue();  // unboxing per byte!
}
```

- **Impact**: O(n) autoboxing + O(n) unboxing + ArrayList overhead for every SOAP response
- **Replacement**: `is.readAllBytes()` (Java 9+) or `ByteArrayOutputStream` with `toByteArray()`
