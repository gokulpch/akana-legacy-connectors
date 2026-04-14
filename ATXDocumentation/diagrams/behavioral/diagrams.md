# Behavioral Diagrams

> **Back to**: [README](../../README.md) · **Related**: [Workflows](../../behavior/workflows.md) · [Decision Logic](../../behavior/decision-logic.md)

---

## 1. Sequence Diagram — Catalog Sync Chained REST → SOAP Flow

```
Gateway          Handler           Cache         REST Client      SOAP Client       Provider
  │                 │                │                │                │               │
  │ handleRequest() │                │                │                │               │
  │────────────────►│                │                │                │               │
  │                 │ getHandle(key) │                │                │               │
  │                 │───────────────►│                │                │               │
  │                 │                │                │                │               │
  │                 │    [CACHE MISS: null]           │                │               │
  │                 │◄───────────────│                │                │               │
  │                 │                │                │                │               │
  │                 │ fetchHandle()  │                │                │               │
  │                 │───────────────────────────────►│                │               │
  │                 │                │               │ POST form-url  │               │
  │                 │                │               │───────────────────────────────►│
  │                 │                │               │ JSON {handle,   │               │
  │                 │                │               │  expires_in}    │               │
  │                 │                │               │◄───────────────────────────────│
  │                 │ SessionHandle  │               │                │               │
  │                 │◄──────────────────────────────│                │               │
  │                 │                │                │                │               │
  │                 │ putHandle()    │                │                │               │
  │                 │───────────────►│                │                │               │
  │                 │                │                │                │               │
  │                 │ startCatalogSessionWithHandle(handle)           │               │
  │                 │──────────────────────────────────────────────►│               │
  │                 │                │               │ POST SOAP XML  │               │
  │                 │                │               │               │───────────────►│
  │                 │                │               │  SOAP Response │               │
  │                 │                │               │               │◄───────────────│
  │                 │ CatalogResponse│               │                │               │
  │                 │◄─────────────────────────────────────────────│               │
  │                 │                │                │                │               │
  │                 │ [CHECK: responseCode==0]        │                │               │
  │                 │ [CHECK: handle!=null, locale!=null]              │               │
  │                 │                │                │                │               │
  │                 │ putCursor()    │                │                │               │
  │                 │───────────────►│                │                │               │
  │                 │                │                │                │               │
  │    success      │                │                │                │               │
  │◄────────────────│                │                │                │               │
```

---

## 2. Sequence Diagram — Provider Fetch Dual-Shape Flow with Quota

```
Gateway          Handler         QuotaCache      FetchClient        Provider
  │                 │                │                │                │
  │ handleRequest() │                │                │                │
  │────────────────►│                │                │                │
  │                 │ tryAcquire(ip) │                │                │
  │                 │───────────────►│                │                │
  │                 │                │ [prune >24h]   │                │
  │                 │                │ [check count]  │                │
  │                 │  true          │                │                │
  │                 │◄───────────────│                │                │
  │                 │                │                │                │
  │                 │ get(ip)        │                │                │
  │                 │───────────────►│                │                │
  │                 │  null (miss)   │                │                │
  │                 │◄───────────────│                │                │
  │                 │                │                │                │
  │                 │ [preferredVerb == "PUT"]        │                │
  │                 │                │                │                │
  │                 │ fetchViaPut(req)                │                │
  │                 │──────────────────────────────►│                │
  │                 │                │               │ PUT ?account=.. │
  │                 │                │               │────────────────►│
  │                 │                │               │ JSON {cacheKey, │
  │                 │                │               │  expiresIn,data}│
  │                 │                │               │◄────────────────│
  │                 │ FetchResponse  │               │                │
  │                 │◄─────────────────────────────│                │
  │                 │                │                │                │
  │                 │ recordFetch()  │                │                │
  │                 │───────────────►│                │                │
  │                 │                │                │                │
  │    success      │                │                │                │
  │◄────────────────│                │                │                │
```

---

## 3. Activity Diagram — Cache Cascade Invalidation

```
                    ┌─────────────────┐
                    │ getHandle(key)  │
                    └────────┬────────┘
                             │
                    ┌────────▼────────┐
                    │ handle = map    │
                    │ .get(key)       │
                    └────────┬────────┘
                             │
                   ┌─────────▼─────────┐
                   │ handle == null?    │
                   └─────┬───────┬─────┘
                    YES  │       │ NO
                         │       │
              ┌──────────▼──┐  ┌─▼──────────────┐
              │ return null  │  │ handle.isExpired│
              └─────────────┘  │ ()?             │
                               └──┬──────────┬───┘
                            YES   │          │ NO
                                  │          │
                    ┌─────────────▼──┐  ┌────▼────────┐
                    │ CASCADE:       │  │ return      │
                    │ remove handle  │  │ handle      │
                    │ from map       │  └─────────────┘
                    └────────┬───────┘
                             │
                    ┌────────▼────────┐
                    │ invalidate      │
                    │ ChildrenOf      │
                    │ Internal(key)   │
                    └────────┬────────┘
                             │
                    ┌────────▼────────┐
                    │ Remove ALL      │
                    │ child cursors   │
                    │ from            │
                    │ cursorsByParent │
                    └────────┬────────┘
                             │
                    ┌────────▼────────┐
                    │ return null     │
                    │ (cache miss)    │
                    └─────────────────┘
```

---

## 4. State Diagram — Session Handle Lifecycle

```
                  ┌──────────┐
                  │  (new)   │
                  └────┬─────┘
                       │ fetchHandle() returns
                       ▼
              ┌─────────────────┐
              │    FRESH        │
              │  issuedAt = now │
              │  ttl = parentTTL│
              └────────┬────────┘
                       │ putHandle()
                       ▼
              ┌─────────────────┐
              │    CACHED       │──────────────────┐
              │  in handles map │                  │ getHandle()
              │                 │◄────────────────┘ && !expired
              └────────┬────────┘
                       │ getHandle() && isExpired()
                       ▼
              ┌─────────────────┐
              │    EXPIRED      │
              │  removed from   │
              │  handles map    │
              └────────┬────────┘
                       │ CASCADE: invalidateChildrenOfInternal()
                       ▼
              ┌─────────────────┐
              │  CASCADE-       │
              │  INVALIDATED    │
              │  all children   │
              │  removed        │
              └────────┬────────┘
                       │
                       ▼
              ┌─────────────────┐
              │    GONE         │
              │  null returned  │
              │  → new fetch    │
              └─────────────────┘
```
