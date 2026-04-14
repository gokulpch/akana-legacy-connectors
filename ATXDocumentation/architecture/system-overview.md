# System Overview — Akana Legacy Connectors

> **Back to**: [README](../README.md) · **Related**: [Components](components.md) · [Dependencies](dependencies.md) · [Patterns](patterns.md)
> **Diagrams**: [Architecture Diagrams](../diagrams/architecture/)

---

## High-Level Architecture

The system comprises two OSGi bundles deployed inside an **Akana API Gateway**. Each bundle acts as a **policy handler** — a gateway-interceptor that transforms inbound API requests into outbound calls to external provider APIs. The gateway routes traffic to the appropriate bundle based on WS-Policy attachment configuration.

```
┌──────────────────────────────────────────────────────────────────────────┐
│                          AKANA API GATEWAY                               │
│                                                                          │
│  ┌───────────────────────────┐    ┌───────────────────────────────────┐  │
│  │  catalog-sync-connector   │    │  provider-fetch-connector         │  │
│  │  (OSGi Bundle)            │    │  (OSGi Bundle)                    │  │
│  │                           │    │                                   │  │
│  │  CatalogSyncPolicyHandler │    │  FetchPolicyHandler               │  │
│  │    ├── HandleCursorCache  │    │    ├── IpBoundQuotaCache          │  │
│  │    ├── SessionHandleClient│    │    ├── LegacyFetchClient          │  │
│  │    ├── CatalogSoapClient  │    │    └── IsoExpiryParser            │  │
│  │    └── PolicyXmlReader    │    │    └── PolicyXmlReader             │  │
│  └───────────┬───────────────┘    └──────────────┬────────────────────┘  │
│              │                                    │                      │
└──────────────┼────────────────────────────────────┼──────────────────────┘
               │                                    │
     ┌─────────┴──────────┐               ┌────────┴──────────┐
     │  External Provider  │               │  External Provider │
     │  (Catalog Service)  │               │  (Fetch Service)   │
     │  REST + SOAP APIs   │               │  REST API (PUT/POST│
     └────────────────────┘                └───────────────────┘
```

---

## Gateway Integration Model

### OSGi Service Registration Chain

Each connector follows an identical registration chain:

```
MANIFEST.MF  →  BundleActivator  →  bundle-descriptor.xml  →  PolicyHandler impl
    │                 │                      │                        │
    │ declares        │ instantiates         │ maps interface         │ handles
    │ Bundle-Activator│ handler in start()   │ to implementation      │ requests
```

**catalog-sync-connector chain:**
1. `MANIFEST.MF`: `Bundle-Activator: com.acme.demo.catalog.BundleActivator`
2. `BundleActivator.start()`: creates `CatalogSyncPolicyHandler`, calls `init()`
3. `bundle-descriptor.xml`: maps `com.akana.policy.PolicyHandler` → `com.acme.demo.catalog.CatalogSyncHandler`
4. `deployment.xml`: attaches policy `catalog-sync.xml` to `CatalogService` (WSDL QName)

**provider-fetch-connector chain:**
1. `MANIFEST.MF`: `Bundle-Activator: com.acme.demo.fetch.BundleActivator`
2. `BundleActivator.start()`: creates `FetchPolicyHandler`, calls `init()`
3. `bundle-descriptor.xml`: maps `com.akana.policy.PolicyHandler` → `com.acme.demo.fetch.FetchPolicyHandler`
4. `deployment.xml`: attaches policy `provider-fetch.xml` to `ProviderFetchService` (REST)

### Configuration Layering

Configuration flows from three sources, read at startup:

| Layer | Source | Read By | Example Values |
|-------|--------|---------|----------------|
| WS-Policy XML | `catalog-sync.xml` / `provider-fetch.xml` | `PolicyXmlReader` (DOM) | timeout=30000ms, cacheTtl parent=3600s/child=900s, rateLimit=24/24h |
| config.properties | classpath resource | `Properties.load()` in client constructors | endpoints, clientId, grantType, preferredVerb |
| Hardcoded defaults | Java source code | Fallback in PolicyXmlReader / clients | Same values as XML (fail-safe) |

**Priority**: WS-Policy XML overrides properties which override hardcoded defaults.

---

## Connector Roles

### catalog-sync-connector
- **Function**: Synchronizes catalog data from an external SOAP provider
- **Pattern**: Two-step chained call (REST → SOAP) with parent-child cache cascade
- **Protocol**: REST POST (form-urlencoded) to obtain a session handle, then SOAP POST (XML envelope) using that handle to fetch catalog data

### provider-fetch-connector
- **Function**: Fetches provider data with IP-bound rate limiting
- **Pattern**: Dual request shapes (PUT query-params / POST JSON body) with rolling-window quota
- **Protocol**: REST PUT or POST to a single endpoint, selected by configuration

---

## Deployment Model

Both bundles are packaged as standard OSGi JARs with:
- `META-INF/MANIFEST.MF` for OSGi framework metadata
- `akana/` resource directory for Akana-specific descriptors
- `config.properties` on the classpath root for endpoint configuration
- Auto-start enabled at start-level 10 (per `deployment.xml`)
