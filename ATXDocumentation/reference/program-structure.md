# Program Structure — Complete Hierarchy

> **Back to**: [README](../README.md) · **Related**: [Components](../architecture/components.md) · [Interfaces](interfaces.md) · [Data Models](data-models.md)

---

## catalog-sync-connector

### Package: `com.acme.demo.catalog` (exported)
```
BundleActivator
  ├── start(BundleContext): void
  └── stop(BundleContext): void

CatalogSyncPolicyHandler extends PolicyHandler
  ├── CatalogSyncPolicyHandler()                       [constructor]
  ├── init(): void                                     [INV-X-01]
  ├── handleRequest(Object, Object): void              [INV-CS-01/02/03/04]
  └── destroy(): void
```

### Package: `com.acme.demo.catalog.cache`
```
HandleCursorCache
  ├── HandleCursorCache()                              [constructor]
  ├── putHandle(String, SessionHandle): void
  ├── getHandle(String): SessionHandle                 [INV-CS-04 cascade]
  ├── putCursor(String, CatalogCursor): void
  ├── getCursor(String, String): CatalogCursor
  ├── invalidateChildrenOf(String): void               [INV-CS-04 explicit]
  ├── invalidateChildrenOfInternal(String): void       [private]
  └── clear(): void
```

### Package: `com.acme.demo.catalog.client`
```
CatalogSoapClient
  ├── CatalogSoapClient()                              [constructor]
  ├── loadConfiguration(): void                        [private]
  ├── startCatalogSessionWithHandle(String): CatalogResponse  [INV-CS-01/02/03]
  ├── parseSoapResponse(byte[]): CatalogResponse       [private]
  ├── getElementText(Document, String): String          [private]
  └── readAllBytes(InputStream): byte[]                [private]

SessionHandleClient
  ├── SessionHandleClient()                            [constructor]
  ├── loadConfiguration(): void                        [private]
  └── fetchHandle(): SessionHandle                     [INV-CS-01]
```

### Package: `com.acme.demo.catalog.model`
```
CatalogCursor
  ├── CatalogCursor()                                  [no-arg]
  ├── CatalogCursor(String, String, long, long, int)   [all-args]
  ├── getCursorId(): String / setCursorId(String)
  ├── getParentHandle(): String / setParentHandle(String)
  ├── getIssuedAtMillis(): long / setIssuedAtMillis(long)
  ├── getTtlMillis(): long / setTtlMillis(long)
  ├── getPageOffset(): int / setPageOffset(int)
  ├── isExpired(): boolean
  └── toString(): String

CatalogResponse
  ├── CatalogResponse()                                [no-arg]
  ├── getResponseCode(): int / setResponseCode(int)    [INV-CS-02]
  ├── getHandle(): String / setHandle(String)           [INV-CS-03]
  ├── getLocale(): String / setLocale(String)           [INV-CS-03]
  ├── isNewAlert(): boolean / setNewAlert(boolean)      [INV-CS-03]
  ├── getItems(): List / setItems(List)                [raw type]
  ├── getCursor(): String / setCursor(String)
  ├── isSuccess(): boolean                              [INV-CS-02: responseCode==0]
  └── toString(): String

SessionHandle
  ├── SessionHandle()                                  [no-arg]
  ├── SessionHandle(String, long, long)                [all-args]
  ├── getHandle(): String / setHandle(String)
  ├── getIssuedAtMillis(): long / setIssuedAtMillis(long)
  ├── getTtlMillis(): long / setTtlMillis(long)
  ├── isExpired(): boolean
  └── toString(): String
```

### Package: `com.acme.demo.catalog.util`
```
PolicyXmlReader
  ├── PolicyXmlReader()                                [constructor, loads XML]
  ├── loadPolicyDocument(): void                       [private]
  ├── readTimeoutMillis(): int                         [INV-X-01]
  ├── readParentTtlSeconds(): long                     [INV-CS-04]
  └── readChildTtlSeconds(): long                      [INV-CS-04]
```

### Package: `com.akana.policy` (fictional stub)
```
PolicyHandler [abstract]
  ├── handleRequest(Object, Object): void              [abstract]
  ├── init(): void                                     [default no-op]
  └── destroy(): void                                  [default no-op]
```

---

## provider-fetch-connector

### Package: `com.acme.demo.fetch` (exported)
```
BundleActivator
  ├── start(BundleContext): void
  └── stop(BundleContext): void

FetchPolicyHandler extends PolicyHandler
  ├── FetchPolicyHandler()                             [constructor]
  ├── init(): void                                     [INV-X-01]
  ├── loadPreferredVerb(): void                        [private]
  ├── handleRequest(Object, Object): void              [INV-PF-01/02/03/04]
  └── destroy(): void

IpBoundQuotaCache
  ├── IpBoundQuotaCache(int)                           [constructor]
  ├── tryAcquire(String): boolean                      [INV-PF-02/03]
  ├── recordFetch(String, FetchResponse): void
  ├── get(String): FetchResponse                       [uses IsoExpiryParser]
  └── demonstrateJedisShape(): void                    [dead code, INV-PF-05]

IsoExpiryParser [static utility]
  ├── parseExpiryTimestamp(String): Date               [INV-PF-04, KNOWN BUG]
  └── isExpired(String): boolean                       [fail-safe]

LegacyFetchClient
  ├── LegacyFetchClient()                              [constructor]
  ├── loadConfiguration(): void                        [private]
  ├── fetchViaPut(FetchRequest): FetchResponse         [INV-PF-01 Shape A]
  ├── fetchViaPost(FetchRequest): FetchResponse        [INV-PF-01 Shape B]
  └── parseResponse(InputStream): FetchResponse        [private, INV-PF-04]
```

### Package: `com.acme.demo.fetch.model`
```
FetchRequest
  ├── FetchRequest()                                   [no-arg]
  ├── FetchRequest(String, String, String)             [all-args]
  ├── getAccount(): String / setAccount(String)
  ├── getRegion(): String / setRegion(String)
  ├── getBrandID(): String / setBrandID(String)        [INV-PF-01: exact name]
  └── toString(): String

FetchResponse
  ├── FetchResponse()                                  [no-arg]
  ├── FetchResponse(Map, String, String)               [all-args]
  ├── getPayload(): Map / setPayload(Map)              [raw type]
  ├── getCacheKey(): String / setCacheKey(String)
  ├── getExpiresIn(): String / setExpiresIn(String)    [INV-PF-04: raw ISO]
  └── toString(): String
```

### Package: `com.acme.demo.fetch.util`
```
PolicyXmlReader
  ├── PolicyXmlReader()                                [constructor, loads XML]
  ├── loadPolicyDocument(): void                       [private]
  ├── readTimeoutMillis(): int                         [INV-X-01]
  └── readRateLimitPerIp(): int                        [INV-PF-02]
```

### Package: `com.akana.policy` (fictional stub — same as catalog-sync)
```
PolicyHandler [abstract]
  ├── handleRequest(Object, Object): void              [abstract]
  ├── init(): void
  └── destroy(): void
```
