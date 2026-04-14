# Structural Diagrams

> **Back to**: [README](../../README.md) · **Related**: [Components](../../architecture/components.md) · [Dependencies](../../architecture/dependencies.md)

---

## 1. Component Diagram — OSGi Bundle Structure

```
┌─────────────────────────────────────────────────────────────────────┐
│                     akana-legacy-connectors (POM)                    │
│                                                                     │
│  ┌─────────────────────────────┐  ┌──────────────────────────────┐ │
│  │  catalog-sync-connector     │  │  provider-fetch-connector    │ │
│  │  (OSGi Bundle JAR)          │  │  (OSGi Bundle JAR)           │ │
│  │                             │  │                              │ │
│  │  ┌─ Java ─────────────┐    │  │  ┌─ Java ──────────────┐    │ │
│  │  │ BundleActivator     │    │  │  │ BundleActivator      │    │ │
│  │  │ CatalogSyncPolicy   │    │  │  │ FetchPolicyHandler   │    │ │
│  │  │   Handler            │    │  │  │ IpBoundQuotaCache    │    │ │
│  │  │ HandleCursorCache   │    │  │  │ IsoExpiryParser      │    │ │
│  │  │ SessionHandleClient │    │  │  │ LegacyFetchClient    │    │ │
│  │  │ CatalogSoapClient   │    │  │  │ PolicyXmlReader      │    │ │
│  │  │ PolicyXmlReader     │    │  │  │ FetchRequest         │    │ │
│  │  │ SessionHandle       │    │  │  │ FetchResponse        │    │ │
│  │  │ CatalogResponse     │    │  │  │ PolicyHandler (stub) │    │ │
│  │  │ CatalogCursor       │    │  │  └──────────────────────┘    │ │
│  │  │ PolicyHandler (stub)│    │  │                              │ │
│  │  └─────────────────────┘    │  │  ┌─ XML ───────────────┐    │ │
│  │                             │  │  │ MANIFEST.MF          │    │ │
│  │  ┌─ XML ──────────────┐    │  │  │ bundle-descriptor    │    │ │
│  │  │ MANIFEST.MF         │    │  │  │ deployment.xml       │    │ │
│  │  │ bundle-descriptor   │    │  │  │ provider-fetch.xml   │    │ │
│  │  │ deployment.xml      │    │  │  │ fetch-rest.xml       │    │ │
│  │  │ catalog-sync.xml    │    │  │  │ config.properties    │    │ │
│  │  │ catalog.wsdl        │    │  │  └──────────────────────┘    │ │
│  │  │ catalog.xsd         │    │  │                              │ │
│  │  │ config.properties   │    │  └──────────────────────────────┘ │
│  │  └─────────────────────┘    │                                   │
│  └─────────────────────────────┘                                   │
└─────────────────────────────────────────────────────────────────────┘
```

---

## 2. Class Diagram — catalog-sync-connector

```
                    ┌──────────────────────┐
                    │   PolicyHandler      │
                    │   (abstract stub)    │
                    │──────────────────────│
                    │ + handleRequest()    │
                    │ + init()             │
                    │ + destroy()          │
                    └──────────┬───────────┘
                               │ extends
                    ┌──────────┴───────────┐
                    │ CatalogSyncPolicy    │
                    │ Handler              │
                    │──────────────────────│
                    │ - policyReader       │───────► PolicyXmlReader
                    │ - cache              │───────► HandleCursorCache
                    │ - handleClient       │───────► SessionHandleClient
                    │ - soapClient         │───────► CatalogSoapClient
                    │ - timeoutMillis      │
                    │ - parentTtlSeconds   │
                    │ - childTtlSeconds    │
                    └──────────────────────┘

HandleCursorCache              SessionHandleClient
│ - handles: Map               │ + fetchHandle(): SessionHandle
│ - cursorsByParent: Map       └───────────────────────┐
│ + putHandle()                                        │
│ + getHandle() ──[cascade]──► invalidateChildren      │
│ + putCursor()                                        ▼
│ + getCursor()                              ┌─────────────────┐
└──────┬───────────────┐                     │  SessionHandle   │
       │               │                     │ - handle         │
       ▼               ▼                     │ - issuedAtMillis │
  SessionHandle   CatalogCursor              │ - ttlMillis      │
                  │ - cursorId               │ + isExpired()    │
                  │ - parentHandle           └─────────────────┘
                  │ - ttlMillis
                  │ + isExpired()            CatalogSoapClient
                  └─────────────            │ + startCatalogSessionWithHandle()
                                            └──────────────────┐
                                                               ▼
                                                     ┌─────────────────┐
                                                     │ CatalogResponse  │
                                                     │ - responseCode   │
                                                     │ - handle, locale │
                                                     │ - newAlert       │
                                                     │ - cursor, items  │
                                                     │ + isSuccess()    │
                                                     └─────────────────┘
```

---

## 3. Class Diagram — provider-fetch-connector

```
                    ┌──────────────────────┐
                    │   PolicyHandler      │
                    │   (abstract stub)    │
                    └──────────┬───────────┘
                               │ extends
                    ┌──────────┴───────────┐
                    │ FetchPolicyHandler   │
                    │──────────────────────│
                    │ - policyReader       │───────► PolicyXmlReader
                    │ - quotaCache         │───────► IpBoundQuotaCache
                    │ - fetchClient        │───────► LegacyFetchClient
                    │ - timeoutMillis      │
                    │ - rateLimitPerIp     │
                    │ - preferredVerb      │
                    └──────────────────────┘

IpBoundQuotaCache                    LegacyFetchClient
│ - quotaStore: Map                  │ + fetchViaPut(FetchRequest)
│ - responseCache: Map               │ + fetchViaPost(FetchRequest)
│ - jedisPool: JedisPool (null)      └──────────┬───────────┐
│ + tryAcquire(ip): boolean                     │           │
│ + get(ip): FetchResponse ──► IsoExpiryParser  ▼           ▼
│ + recordFetch(ip, response)          ┌────────────┐ ┌─────────────┐
└─────────────────────────────         │FetchRequest │ │FetchResponse│
                                       │ - account   │ │ - payload   │
IsoExpiryParser (static)               │ - region    │ │ - cacheKey  │
│ + parseExpiryTimestamp()             │ - brandID   │ │ - expiresIn │
│ + isExpired()                        └────────────┘ └─────────────┘
└─────────────────────
```

---

## 4. Deployment Architecture

```
┌──────────────────────────────────────────────────────────────┐
│                    AKANA API GATEWAY                          │
│                    (OSGi Container)                           │
│                                                              │
│  ┌─────────────────────┐    ┌──────────────────────────┐    │
│  │ catalog-sync-connector│   │ provider-fetch-connector  │    │
│  │ Bundle v1.0.0        │   │ Bundle v1.0.0             │    │
│  │ Start Level: 10      │   │ Start Level: 10           │    │
│  │ Auto-start: true     │   │ Auto-start: true          │    │
│  └──────────┬───────────┘   └────────────┬──────────────┘    │
│             │                             │                   │
└─────────────┼─────────────────────────────┼───────────────────┘
              │                             │
    ┌─────────┴──────────┐       ┌──────────┴──────────┐
    │  Provider API       │       │  Provider API        │
    │  (Catalog)          │       │  (Fetch)             │
    │                     │       │                      │
    │  REST: /session-    │       │  REST: /v1/data/     │
    │    handle/issue     │       │    fetch             │
    │  SOAP: /catalog/    │       │  (PUT or POST)       │
    │    soap             │       │                      │
    └─────────────────────┘       └──────────────────────┘
```
