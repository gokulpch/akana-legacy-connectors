# Data Models — Type Definitions and Relationships

> **Back to**: [README](../README.md) · **Related**: [Interfaces](interfaces.md) · [API Reference](api-reference.md) · [Program Structure](program-structure.md)

---

## catalog-sync-connector Models

### SessionHandle
- **Package**: `com.acme.demo.catalog.model`
- **Purpose**: Represents a session handle obtained from the REST endpoint (INV-CS-01 step 1)
- **Lifecycle**: Created by `SessionHandleClient.fetchHandle()`, cached by `HandleCursorCache` with parent TTL

| Field | Type | Description | Invariant |
|-------|------|-------------|-----------|
| `handle` | `String` | Opaque session handle value from provider | INV-CS-01: passed verbatim to SOAP call |
| `issuedAtMillis` | `long` | `System.currentTimeMillis()` at creation | Used for expiry calculation |
| `ttlMillis` | `long` | Time-to-live in milliseconds | INV-CS-04: set from parentTtlSeconds * 1000 |

- **Key method**: `isExpired()` → `(System.currentTimeMillis() - issuedAtMillis) > ttlMillis`

### CatalogResponse
- **Package**: `com.acme.demo.catalog.model`
- **Purpose**: Response envelope from SOAP `startCatalogSessionWithHandle` operation
- **Lifecycle**: Created by `CatalogSoapClient.parseSoapResponse()`, validated by `CatalogSyncPolicyHandler`

| Field | Type | Description | Invariant |
|-------|------|-------------|-----------|
| `responseCode` | `int` | Provider success/failure code | INV-CS-02: must be named exactly `responseCode`; success == 0 |
| `handle` | `String` | Returned session handle | INV-CS-03: must be named exactly `handle` |
| `locale` | `String` | Locale identifier | INV-CS-03: must be named exactly `locale` |
| `newAlert` | `boolean` | New alert flag | INV-CS-03: must be named exactly `newAlert` |
| `cursor` | `String` | Pagination cursor (optional) | Used for child cache entry |
| `items` | `List` (raw) | List of catalog items (DOM Elements) | Raw type — no generics |

- **Key method**: `isSuccess()` → `responseCode == 0`

### CatalogCursor
- **Package**: `com.acme.demo.catalog.model`
- **Purpose**: Represents a paged cursor derived from a parent session handle
- **Lifecycle**: Created by `CatalogSyncPolicyHandler`, stored in `HandleCursorCache.cursorsByParent`

| Field | Type | Description | Invariant |
|-------|------|-------------|-----------|
| `cursorId` | `String` | Cursor identifier from provider | — |
| `parentHandle` | `String` | Handle of parent `SessionHandle` | INV-CS-04: links child to parent |
| `issuedAtMillis` | `long` | Creation timestamp | Used for expiry |
| `ttlMillis` | `long` | Time-to-live | INV-CS-04: set from childTtlSeconds * 1000 |
| `pageOffset` | `int` | Current page offset | — |

- **Key method**: `isExpired()` → `(System.currentTimeMillis() - issuedAtMillis) > ttlMillis`

---

## provider-fetch-connector Models

### FetchRequest
- **Package**: `com.acme.demo.fetch.model`
- **Purpose**: Request model for provider data fetch
- **Lifecycle**: Created by `FetchPolicyHandler`, passed to `LegacyFetchClient`

| Field | Type | Description | Invariant |
|-------|------|-------------|-----------|
| `account` | `String` | Account identifier | INV-PF-01: used as query param (PUT) and JSON key (POST) |
| `region` | `String` | Region identifier | INV-PF-01: same dual usage |
| `brandID` | `String` | Brand identifier | INV-PF-01: exact name `brandID` (camelCase with capital ID) |

### FetchResponse
- **Package**: `com.acme.demo.fetch.model`
- **Purpose**: Response model from provider data fetch
- **Lifecycle**: Created by `LegacyFetchClient.parseResponse()`, cached by `IpBoundQuotaCache`

| Field | Type | Description | Invariant |
|-------|------|-------------|-----------|
| `payload` | `Map` (raw) | Key-value data payload | Raw type — no generics |
| `cacheKey` | `String` | Provider-assigned cache key | — |
| `expiresIn` | `String` | ISO-8601 timestamp as raw string | INV-PF-04: not parsed to Date; e.g. `"2026-04-20T13:13:15.686Z"` |

---

## Relationships

```
SessionHandle ─────────────┐
  (parent, TTL=3600s)      │ parent-child (INV-CS-04)
                           ▼
                    CatalogCursor (child, TTL=900s)
                      └── parentHandle → SessionHandle.handle

CatalogResponse ← parsed from ← SOAP XML (catalog.xsd)
  └── responseCode, handle, locale, newAlert, cursor, items

FetchRequest ──→ LegacyFetchClient ──→ FetchResponse
  (account,       fetchViaPut() or       (payload,
   region,        fetchViaPost()          cacheKey,
   brandID)                               expiresIn)
```

---

## XSD-to-Model Mapping (catalog-sync)

| XSD Element | XSD Type | Java Model | Java Field | Java Type |
|-------------|----------|------------|------------|-----------|
| `responseCode` | `xs:int` | `CatalogResponse` | `responseCode` | `int` |
| `handle` | `xs:string` | `CatalogResponse` | `handle` | `String` |
| `locale` | `xs:string` | `CatalogResponse` | `locale` | `String` |
| `newAlert` | `xs:boolean` | `CatalogResponse` | `newAlert` | `boolean` |
| `cursor` | `xs:string` | `CatalogResponse` | `cursor` | `String` |
| `catalogItem` | `tns:CatalogItem` | `CatalogResponse` | `items` (List) | raw `List` of DOM `Element` |
| `clientId` | `xs:string` | — | `SessionHandleClient.clientId` | `String` |
| `grantType` | `xs:string` | — | `SessionHandleClient.grantType` | `String` |
| `pageSize` | `xs:int` | — | hardcoded `50` in SOAP envelope | — |
| `pageNumber` | `xs:int` | — | hardcoded `1` in SOAP envelope | — |
