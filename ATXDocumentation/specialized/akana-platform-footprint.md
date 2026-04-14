# Akana Platform Footprint

> **Back to**: [README](../README.md) · **Related**: [System Overview](../architecture/system-overview.md) · [Cross-Layer Wiring](cross-layer-wiring.md) · [Components](../architecture/components.md)

---

## Per-Connector Akana-Specific File Inventory

### catalog-sync-connector

| # | File | Role | Key Content |
|---|------|------|-------------|
| 1 | `META-INF/MANIFEST.MF` | OSGi bundle metadata | `Bundle-Activator: com.acme.demo.catalog.BundleActivator`, Import/Export-Package |
| 2 | `BundleActivator.java` | OSGi lifecycle | `start()`: creates handler, calls `init()`. `stop()`: calls `destroy()` |
| 3 | `akana/policy/catalog-sync.xml` | WS-Policy configuration | `lg:timeout`, `lg:cacheTtl`, `lg:faultMapping`, `lg:endpoints`, `lg:retry` |
| 4 | `akana/service/catalog.wsdl` | SOAP contract | `CatalogServicePortType` with `startCatalogSessionWithHandle` operation |
| 5 | `akana/service/catalog.xsd` | XML Schema | `StartCatalogSessionRequest/Response`, `SessionHandleRequest/Response`, `CatalogItem` |
| 6 | `akana/deployment.xml` | Akana deployment descriptor | Policy attachment: `catalog-sync.xml` → `CatalogService`, auto-start=true |
| 7 | `akana/bundle-descriptor.xml` | OSGi service registration | Maps `PolicyHandler` interface → `CatalogSyncHandler` implementation |
| 8 | `PolicyHandler.java` | Base class stub | Abstract: `handleRequest()`, `init()`, `destroy()` — fictional Akana contract |
| 9 | `config.properties` | Endpoint/credential config | REST+SOAP endpoints, clientId, grantType, cache settings, retry settings |

### provider-fetch-connector

| # | File | Role | Key Content |
|---|------|------|-------------|
| 1 | `META-INF/MANIFEST.MF` | OSGi bundle metadata | `Bundle-Activator: com.acme.demo.fetch.BundleActivator`, includes `redis.clients.jedis` in Import-Package |
| 2 | `BundleActivator.java` | OSGi lifecycle | `start()`: creates handler, calls `init()`. `stop()`: calls `destroy()` |
| 3 | `akana/policy/provider-fetch.xml` | WS-Policy configuration | `lg:timeout`, `lg:rateLimit`, `lg:faultMapping`, `lg:endpoints`, `lg:retry` |
| 4 | `akana/service/fetch-rest.xml` | REST service descriptor | Two shapes: PUT with query params (Shape A), POST with JSON body (Shape B) |
| 5 | `akana/deployment.xml` | Akana deployment descriptor | Policy attachment: `provider-fetch.xml` → `ProviderFetchService`, auto-start=true |
| 6 | `akana/bundle-descriptor.xml` | OSGi service registration | Maps `PolicyHandler` interface → `FetchPolicyHandler` implementation |
| 7 | `PolicyHandler.java` | Base class stub | Same as catalog-sync (different source path: `akana/policy/` vs `com/akana/policy/`) |
| 8 | `config.properties` | Endpoint/Redis config | Fetch endpoint, preferredVerb, Redis host/port/timeout, retry settings |

---

## Akana Pattern Roles

### OSGi MANIFEST.MF
- Declares bundle identity (`Bundle-SymbolicName`, `Bundle-Version`)
- Registers `Bundle-Activator` class for lifecycle management
- Lists all required packages (`Import-Package`) for OSGi dependency resolution
- Exports public packages (`Export-Package`) for inter-bundle visibility

### BundleActivator
- Implements `org.osgi.framework.BundleActivator`
- `start(BundleContext)`: instantiates and initializes the policy handler
- `stop(BundleContext)`: destroys the policy handler and cleans up
- Note: In real Akana, would also call `context.registerService()` — simplified here

### WS-Policy XML
- Follows WS-Policy 1.5 structure (`wsp:Policy` / `wsp:ExactlyOne` / `wsp:All`)
- Custom namespace elements under `lg:` prefix
- Read at startup by `PolicyXmlReader` via DOM parsing
- **Gap**: Not all XML elements are read by Java (retry, endpoints, faultMapping)

### WSDL / XSD (catalog-sync)
- Standard WSDL 1.1 with SOAP 1.1 binding
- XSD defines request/response types with exact field names (INV-CS-02/03)
- `CatalogServicePortType` with single operation `startCatalogSessionWithHandle`

### REST Descriptor (provider-fetch)
- Akana-proprietary XML format (`rest-service` element)
- Defines two resource operations on `/v1/data/fetch`: PUT (query params) and POST (JSON body)
- Documents request parameters and response media types

### Deployment Descriptor
- Links policy XML to service (by WSDL QName or service name)
- Specifies implementation class
- Controls auto-start and start-level ordering

### Bundle Descriptor
- Maps OSGi service interface to implementation class
- Declares policy name and version properties
- Lists exported packages and optional service references (`LogService`)
- Points to policy files and WSDL/REST descriptors

### PolicyHandler (Base Class)
- Abstract class with 3 methods: `handleRequest()` (abstract), `init()`, `destroy()`
- In real Akana: provided by platform runtime JAR
- Here: fictional stub duplicated in both modules (different source paths, same package `com.akana.policy`)

### config.properties
- Classpath resource loaded by client constructors via `Properties.load()`
- Contains hardcoded endpoints, credentials, and feature flags
- Some values overlap with WS-Policy XML (cache TTL, retry — but XML takes precedence when read)
