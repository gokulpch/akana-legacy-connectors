# Architecture Diagrams

> **Back to**: [README](../../README.md) · **Related**: [System Overview](../../architecture/system-overview.md) · [Patterns](../../architecture/patterns.md)

---

## 1. System Context Diagram

```
┌─────────────┐         ┌────────────────────────────────────┐
│  API        │         │       AKANA API GATEWAY             │
│  Consumers  │ ──────► │                                    │
│  (Callers)  │         │  ┌──────────────────────────────┐  │
└─────────────┘         │  │  catalog-sync-connector       │  │──────► Catalog Provider
                        │  │  (CatalogSyncPolicyHandler)   │  │        (REST + SOAP)
                        │  └──────────────────────────────┘  │
                        │                                    │
                        │  ┌──────────────────────────────┐  │
                        │  │  provider-fetch-connector     │  │──────► Fetch Provider
                        │  │  (FetchPolicyHandler)         │  │        (REST PUT/POST)
                        │  └──────────────────────────────┘  │
                        └────────────────────────────────────┘

Legend:
─────►  HTTP request/response flow
```

---

## 2. Integration Patterns

```
CATALOG-SYNC CONNECTOR: Multi-Protocol Chained Call
═══════════════════════════════════════════════════

  Gateway ────► Handler ────► [Step 1: REST POST] ────► Provider REST API
       ▲           │                                        │
       │           │          SessionHandle ◄───────────────┘
       │           │               │
       │           └────► [Step 2: SOAP POST with handle] ──► Provider SOAP API
       │                                                         │
       └────── CatalogResponse (responseCode, handle, ...) ◄────┘


PROVIDER-FETCH CONNECTOR: Dual HTTP Verb
═══════════════════════════════════════════

  Gateway ────► Handler ────► [Quota Check] ────► [Cache Check]
       ▲           │                                    │
       │           │                              [MISS]│
       │           │                                    ▼
       │           ├────► [config=PUT]  → PUT /v1/data/fetch?account=...
       │           │                                    │
       │           └────► [config=POST] → POST /v1/data/fetch {json body}
       │                                                │
       └─── FetchResponse (cacheKey, expiresIn, data) ◄─┘
```

---

## 3. OSGi Service Registration Map

```
CATALOG-SYNC-CONNECTOR:

  MANIFEST.MF
  ├── Bundle-SymbolicName: com.acme.demo.catalog-sync-connector
  ├── Bundle-Version: 1.0.0
  ├── Bundle-Activator: com.acme.demo.catalog.BundleActivator
  ├── Import-Package: javax.xml.*, org.osgi.*, commons-httpclient, 
  │                    commons-logging, org.w3c.dom, org.xml.sax
  └── Export-Package: com.acme.demo.catalog
         │
         ▼
  bundle-descriptor.xml
  ├── service.interface = com.akana.policy.PolicyHandler
  ├── service.implementation = com.acme.demo.catalog.CatalogSyncHandler
  ├── policy.name = CatalogSync
  └── policy.version = 1.0
         │
         ▼
  deployment.xml
  ├── policy-attachment: catalog-sync.xml → CatalogService (WSDL QName)
  ├── service.wsdl = akana/service/catalog.wsdl
  └── auto-start = true, start-level = 10


PROVIDER-FETCH-CONNECTOR:

  MANIFEST.MF
  ├── Bundle-SymbolicName: com.acme.demo.provider-fetch-connector
  ├── Bundle-Version: 1.0.0
  ├── Bundle-Activator: com.acme.demo.fetch.BundleActivator
  ├── Import-Package: javax.xml.parsers, org.osgi.*, commons-httpclient,
  │                    commons-logging, org.w3c.dom, org.xml.sax,
  │                    redis.clients.jedis
  └── Export-Package: com.acme.demo.fetch
         │
         ▼
  bundle-descriptor.xml
  ├── service.interface = com.akana.policy.PolicyHandler
  ├── service.implementation = com.acme.demo.fetch.FetchPolicyHandler
  ├── policy.name = ProviderFetch
  └── policy.version = 1.0
         │
         ▼
  deployment.xml
  ├── policy-attachment: provider-fetch.xml → ProviderFetchService
  ├── service.rest-descriptor = akana/service/fetch-rest.xml
  └── auto-start = true, start-level = 10
```

---

## 4. Security Boundaries

```
┌───────────────────────────────────────────────────────────────┐
│                                                               │
│  NO SECURITY BOUNDARIES IMPLEMENTED                           │
│  (Synthetic demo — NOT FOR PRODUCTION)                        │
│                                                               │
│  ┌─ Gateway Zone ──────────────────────────────────────────┐  │
│  │                                                         │  │
│  │  Gateway callers ── HTTP (no auth) ──► Policy Handlers  │  │
│  │                                                         │  │
│  │  Policy Handlers ── HTTP (no TLS) ──► External Providers│  │
│  │                                                         │  │
│  │  Credentials: hardcoded in config.properties            │  │
│  │  Logging: System.out.println (may leak sensitive data)  │  │
│  │                                                         │  │
│  └─────────────────────────────────────────────────────────┘  │
│                                                               │
│  In production, Akana gateway provides:                       │
│  • TLS termination          • API key / OAuth validation      │
│  • Rate limiting            • IP whitelisting                 │
│  • Audit logging            • Certificate management          │
│                                                               │
└───────────────────────────────────────────────────────────────┘
```
