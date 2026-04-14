# Components — Per-Connector Breakdown

> **Back to**: [README](../README.md) · [System Overview](system-overview.md) · **Related**: [Program Structure](../reference/program-structure.md) · [Interfaces](../reference/interfaces.md)

---

## catalog-sync-connector (10 classes)

### OSGi Lifecycle
| Class | File | Role |
|-------|------|------|
| `BundleActivator` | `com.acme.demo.catalog.BundleActivator` | OSGi lifecycle hook — instantiates `CatalogSyncPolicyHandler` in `start()`, calls `destroy()` in `stop()`. Logs to `System.out.println`. |

### Policy Handler
| Class | File | Role |
|-------|------|------|
| `CatalogSyncPolicyHandler` | `com.acme.demo.catalog.CatalogSyncPolicyHandler` | Main orchestrator — extends `PolicyHandler`. On `init()`: reads WS-Policy XML via `PolicyXmlReader`, validates cache TTL cascade constraint, initializes cache + clients. On `handleRequest()`: cache check → fetch handle → SOAP call → validate response → store cursor. Implements INV-CS-01 through INV-CS-05, INV-X-01, INV-X-02. |

### Cache
| Class | File | Role |
|-------|------|------|
| `HandleCursorCache` | `com.acme.demo.catalog.cache.HandleCursorCache` | Hand-rolled synchronized `HashMap` cache for session handles (parent) and paged cursors (children). Implements INV-CS-04 (cascade invalidation) and INV-CS-05 (no external cache lib). Two maps: `handles` (key→SessionHandle) and `cursorsByParent` (parentKey→List of CatalogCursor). |

### Clients
| Class | File | Role |
|-------|------|------|
| `SessionHandleClient` | `com.acme.demo.catalog.client.SessionHandleClient` | REST client — first step of chained call (INV-CS-01). POST form-urlencoded to session-handle endpoint. Parses JSON response via crude `indexOf` parsing. Returns `SessionHandle`. Uses Apache HttpClient 3.1. |
| `CatalogSoapClient` | `com.acme.demo.catalog.client.CatalogSoapClient` | SOAP client — second step of chained call (INV-CS-01). POST XML envelope to SOAP endpoint with `SOAPAction` header. Parses response via DOM (`DocumentBuilder`). Returns `CatalogResponse`. Validates INV-CS-02 (responseCode==0) and INV-CS-03 (exact field names). Uses Apache HttpClient 3.1 + `StringBuffer` for SOAP envelope construction. |

### Models
| Class | File | Role |
|-------|------|------|
| `SessionHandle` | `com.acme.demo.catalog.model.SessionHandle` | POJO: `handle` (String), `issuedAtMillis` (long), `ttlMillis` (long). `isExpired()` checks elapsed time. Subject to parent TTL (INV-CS-04). |
| `CatalogResponse` | `com.acme.demo.catalog.model.CatalogResponse` | POJO: `responseCode` (int), `handle` (String), `locale` (String), `newAlert` (boolean), `cursor` (String), `items` (raw List). `isSuccess()` returns `responseCode == 0` (INV-CS-02). Field names must match XSD (INV-CS-03). |
| `CatalogCursor` | `com.acme.demo.catalog.model.CatalogCursor` | POJO: `cursorId` (String), `parentHandle` (String), `issuedAtMillis` (long), `ttlMillis` (long), `pageOffset` (int). `isExpired()` checks elapsed time. Subject to child TTL and parent cascade (INV-CS-04). |

### Utility
| Class | File | Role |
|-------|------|------|
| `PolicyXmlReader` | `com.acme.demo.catalog.util.PolicyXmlReader` | Reads `/akana/policy/catalog-sync.xml` via DOM at construction. Methods: `readTimeoutMillis()` (INV-X-01), `readParentTtlSeconds()` and `readChildTtlSeconds()` (INV-CS-04). Namespace: `http://acme.example.com/akana/policy/catalog`. |

### Akana Stub
| Class | File | Role |
|-------|------|------|
| `PolicyHandler` | `com.akana.policy.PolicyHandler` | Abstract base class — fictional Akana platform stub. Contract: `handleRequest(Object, Object)`, `init()`, `destroy()`. Would be provided by Akana runtime in production. |

---

## provider-fetch-connector (9 classes)

### OSGi Lifecycle
| Class | File | Role |
|-------|------|------|
| `BundleActivator` | `com.acme.demo.fetch.BundleActivator` | OSGi lifecycle hook — instantiates `FetchPolicyHandler` in `start()`, calls `destroy()` in `stop()`. Logs to `System.out.println`. |

### Policy Handler
| Class | File | Role |
|-------|------|------|
| `FetchPolicyHandler` | `com.acme.demo.fetch.FetchPolicyHandler` | Main orchestrator — extends `PolicyHandler`. On `init()`: reads WS-Policy XML via `PolicyXmlReader`, loads preferred HTTP verb from config.properties, initializes quota cache + fetch client. On `handleRequest()`: quota check → cache check → choose PUT/POST → call provider → cache response. Implements INV-PF-01 through INV-PF-05, INV-X-01, INV-X-02. |

### Cache
| Class | File | Role |
|-------|------|------|
| `IpBoundQuotaCache` | `com.acme.demo.fetch.IpBoundQuotaCache` | Hand-rolled synchronized cache with dual purpose: (1) IP quota tracking via `Deque<Long>` of timestamps with rolling 24h window (INV-PF-02/03), (2) response caching (IP→FetchResponse). Imports Jedis 2.9.0 but does NOT connect (INV-PF-05). Has `demonstrateJedisShape()` stub method. |

### Client
| Class | File | Role |
|-------|------|------|
| `LegacyFetchClient` | `com.acme.demo.fetch.LegacyFetchClient` | HTTP client — implements dual request shapes (INV-PF-01): `fetchViaPut()` sends PUT with query params, `fetchViaPost()` sends POST with JSON body. Both parse JSON response via crude `indexOf`. Returns `FetchResponse` with raw ISO-8601 `expiresIn` string (INV-PF-04). Uses Apache HttpClient 3.1 + `StringBuffer`. |

### Parser
| Class | File | Role |
|-------|------|------|
| `IsoExpiryParser` | `com.acme.demo.fetch.IsoExpiryParser` | Static utility — parses ISO-8601 timestamps using `SimpleDateFormat`. **KNOWN BUG** (INV-PF-04): format string `"yyyy-MM-dd'T'HH:mm:ss.SSSZ"` does not correctly handle trailing `Z` in ISO-8601. Creates new `SimpleDateFormat` per call (not thread-safe concern mitigated by instance creation, but wasteful). `isExpired()` returns true if unparseable (fail-safe). |

### Models
| Class | File | Role |
|-------|------|------|
| `FetchRequest` | `com.acme.demo.fetch.model.FetchRequest` | POJO: `account` (String), `region` (String), `brandID` (String). Same fields used in both PUT (query params) and POST (JSON body) per INV-PF-01. |
| `FetchResponse` | `com.acme.demo.fetch.model.FetchResponse` | POJO: `payload` (raw Map), `cacheKey` (String), `expiresIn` (String — raw ISO-8601 per INV-PF-04). |

### Utility
| Class | File | Role |
|-------|------|------|
| `PolicyXmlReader` | `com.acme.demo.fetch.util.PolicyXmlReader` | Reads `/akana/policy/provider-fetch.xml` via DOM at construction. Methods: `readTimeoutMillis()` (INV-X-01), `readRateLimitPerIp()` (INV-PF-02). Namespace: `http://acme.example.com/akana/policy/fetch`. |

### Akana Stub
| Class | File | Role |
|-------|------|------|
| `PolicyHandler` | `com.akana.policy.PolicyHandler` | Abstract base class — identical to catalog-sync's stub but in **different source directory** (`akana/policy/` vs `com/akana/policy/`). Both declare package `com.akana.policy`. Potential classpath conflict. |
