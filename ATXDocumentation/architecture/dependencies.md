# Dependencies

> **Back to**: [README](../README.md) · [System Overview](system-overview.md) · **Related**: [Dependency Analysis](../analysis/dependency-analysis.md) · [Outdated Components](../technical-debt/outdated-components.md)

---

## External Dependencies (with versions)

### Parent POM (`dependencyManagement`)

| GroupId | ArtifactId | Version | Scope | Status | Used By |
|---------|-----------|---------|-------|--------|---------|
| `commons-httpclient` | `commons-httpclient` | **3.1** | compile | **EOL since 2007** | Both modules |
| `commons-logging` | `commons-logging` | **1.2** | compile | Outdated (current 1.3+) | Both modules |
| `javax.xml.ws` | `jaxws-api` | **2.3.1** | compile | **Deprecated** (→ jakarta.xml.ws) | catalog-sync only |
| `redis.clients` | `jedis` | **2.9.0** | compile | Outdated (current 5.x) | provider-fetch only |

### Module-Specific Dependencies

| Module | GroupId | ArtifactId | Version | Scope |
|--------|---------|-----------|---------|-------|
| catalog-sync | `org.osgi` | `org.osgi.core` | 6.0.0 | provided |
| catalog-sync | `commons-httpclient` | `commons-httpclient` | 3.1 | compile |
| catalog-sync | `commons-logging` | `commons-logging` | 1.2 | compile |
| catalog-sync | `javax.xml.ws` | `jaxws-api` | 2.3.1 | compile |
| provider-fetch | `org.osgi` | `org.osgi.core` | 6.0.0 | provided |
| provider-fetch | `commons-httpclient` | `commons-httpclient` | 3.1 | compile |
| provider-fetch | `commons-logging` | `commons-logging` | 1.2 | compile |
| provider-fetch | `redis.clients` | `jedis` | 2.9.0 | compile |

### Build Plugin Dependencies

| Plugin | Version | Status |
|--------|---------|--------|
| `maven-compiler-plugin` | 3.8.1 | Outdated (current 3.13+) |

### JDK Built-in Dependencies (no version tracking)

| Package | Used For | Used By |
|---------|----------|---------|
| `javax.xml.parsers` (DOM) | XML parsing of WS-Policy, SOAP responses | Both modules |
| `org.w3c.dom` | DOM tree navigation | Both modules |
| `org.xml.sax` | SAX error handling (imported in MANIFEST) | Both modules |
| `java.text.SimpleDateFormat` | ISO-8601 timestamp parsing | provider-fetch |
| `java.util.Date` | Timestamp comparison | provider-fetch |

---

## Internal Dependencies (class-to-class)

### catalog-sync-connector

```
BundleActivator
  └── CatalogSyncPolicyHandler

CatalogSyncPolicyHandler
  ├── PolicyHandler (extends)
  ├── PolicyXmlReader
  ├── HandleCursorCache
  ├── SessionHandleClient
  ├── CatalogSoapClient
  ├── CatalogCursor
  ├── CatalogResponse
  └── SessionHandle

HandleCursorCache
  ├── SessionHandle
  ├── CatalogCursor
  └── commons-logging (Log, LogFactory)

CatalogSoapClient
  ├── CatalogResponse
  ├── commons-httpclient (HttpClient, PostMethod, StringRequestEntity)
  ├── javax.xml.parsers (DocumentBuilderFactory, DocumentBuilder)
  └── org.w3c.dom (Document, Element, NodeList)

SessionHandleClient
  ├── SessionHandle
  └── commons-httpclient (HttpClient, PostMethod, StringRequestEntity)

PolicyXmlReader
  ├── javax.xml.parsers (DocumentBuilderFactory, DocumentBuilder)
  └── org.w3c.dom (Document, Element, NodeList)
```

### provider-fetch-connector

```
BundleActivator
  └── FetchPolicyHandler

FetchPolicyHandler
  ├── PolicyHandler (extends)
  ├── PolicyXmlReader
  ├── IpBoundQuotaCache
  ├── LegacyFetchClient
  ├── FetchRequest
  └── FetchResponse

IpBoundQuotaCache
  ├── FetchResponse
  ├── IsoExpiryParser
  └── redis.clients.jedis (Jedis, JedisPool) [imported but NOT connected]

LegacyFetchClient
  ├── FetchRequest
  ├── FetchResponse
  └── commons-httpclient (HttpClient, PostMethod, PutMethod, StringRequestEntity)

IsoExpiryParser
  └── java.text.SimpleDateFormat

PolicyXmlReader
  ├── javax.xml.parsers (DocumentBuilderFactory, DocumentBuilder)
  └── org.w3c.dom (Document, Element, NodeList)
```

---

## Dependency Criticality

| Dependency | Criticality | Rationale |
|-----------|------------|-----------|
| Apache HttpClient 3.1 | **Critical** | All outbound HTTP calls depend on it — REST and SOAP clients |
| DOM (javax.xml.parsers / org.w3c.dom) | **Critical** | All WS-Policy reading + SOAP response parsing depend on DOM |
| commons-logging 1.2 | **Medium** | Used for cache logging only (`HandleCursorCache`) |
| jaxws-api 2.3.1 | **Low** | Imported in MANIFEST.MF but not directly used in application code |
| Jedis 2.9.0 | **Low** | Imported and referenced but never actually connected — synthetic stub |
| OSGi Core 6.0.0 | **Medium** | Provided by runtime — BundleActivator interface dependency |

---

## Cross-Bundle Dependencies

- **No runtime inter-bundle dependency** — each connector operates independently
- **Shared pattern**: Both bundles contain a `PolicyXmlReader` utility class (duplicated, not shared)
- **Shared base class**: Both bundles contain a fictional `PolicyHandler` stub in `com.akana.policy` package
  - catalog-sync: located at `com/akana/policy/PolicyHandler.java`
  - provider-fetch: located at `akana/policy/PolicyHandler.java` (different source path, same package)
  - ⚠️ **Potential classpath conflict** if both bundles are loaded in the same classloader
