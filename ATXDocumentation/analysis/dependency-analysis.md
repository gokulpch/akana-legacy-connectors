# Dependency Analysis

> **Back to**: [README](../README.md) · **Related**: [Dependencies](../architecture/dependencies.md) · [Outdated Components](../technical-debt/outdated-components.md)

---

## Internal Dependency Map

### catalog-sync-connector (class-to-class)

```
BundleActivator
  └──► CatalogSyncPolicyHandler

CatalogSyncPolicyHandler
  ├──► PolicyHandler (extends)
  ├──► PolicyXmlReader (composition)
  ├──► HandleCursorCache (composition)
  ├──► SessionHandleClient (composition)
  ├──► CatalogSoapClient (composition)
  ├──► CatalogCursor (creates)
  ├──► CatalogResponse (receives)
  └──► SessionHandle (receives/stores)

HandleCursorCache
  ├──► SessionHandle (stores/retrieves)
  └──► CatalogCursor (stores/retrieves)

CatalogSoapClient
  └──► CatalogResponse (creates)

SessionHandleClient
  └──► SessionHandle (creates)

PolicyXmlReader
  └── (no internal dependencies — standalone utility)

Model classes (SessionHandle, CatalogResponse, CatalogCursor)
  └── (no internal dependencies — POJOs)
```

### provider-fetch-connector (class-to-class)

```
BundleActivator
  └──► FetchPolicyHandler

FetchPolicyHandler
  ├──► PolicyHandler (extends)
  ├──► PolicyXmlReader (composition)
  ├──► IpBoundQuotaCache (composition)
  ├──► LegacyFetchClient (composition)
  ├──► FetchRequest (creates)
  └──► FetchResponse (receives)

IpBoundQuotaCache
  ├──► FetchResponse (stores/retrieves)
  └──► IsoExpiryParser (static call)

LegacyFetchClient
  ├──► FetchRequest (receives)
  └──► FetchResponse (creates)

IsoExpiryParser
  └── (no internal dependencies — static utility)

PolicyXmlReader
  └── (no internal dependencies — standalone utility)

Model classes (FetchRequest, FetchResponse)
  └── (no internal dependencies — POJOs)
```

---

## External Dependency Map

### Runtime-Critical Dependencies

| Dependency | Version | Used By | Usage |
|-----------|---------|---------|-------|
| `commons-httpclient:commons-httpclient` | **3.1** | `SessionHandleClient`, `CatalogSoapClient`, `LegacyFetchClient` | All outbound HTTP calls — `HttpClient`, `PostMethod`, `PutMethod`, `StringRequestEntity` |
| JDK `javax.xml.parsers` (DOM) | Built-in | Both `PolicyXmlReader` classes, `CatalogSoapClient` | WS-Policy reading, SOAP response parsing — `DocumentBuilderFactory`, `DocumentBuilder` |
| JDK `org.w3c.dom` | Built-in | Both `PolicyXmlReader` classes, `CatalogSoapClient` | DOM tree navigation — `Document`, `Element`, `NodeList` |

### Runtime-Used (Non-Critical) Dependencies

| Dependency | Version | Used By | Usage |
|-----------|---------|---------|-------|
| `commons-logging:commons-logging` | **1.2** | `HandleCursorCache` | Cache operation logging — `Log`, `LogFactory` |
| JDK `java.text.SimpleDateFormat` | Built-in | `IsoExpiryParser` | ISO-8601 timestamp parsing |

### Imported But Not Active

| Dependency | Version | Used By | Status |
|-----------|---------|---------|--------|
| `redis.clients:jedis` | **2.9.0** | `IpBoundQuotaCache` | `JedisPool` field declared null; `demonstrateJedisShape()` never called |
| `javax.xml.ws:jaxws-api` | **2.3.1** | catalog-sync MANIFEST.MF | Listed in `Import-Package` but no direct Java usage found |

### Build-Only Dependencies

| Dependency | Version | Scope | Status |
|-----------|---------|-------|--------|
| `org.osgi:org.osgi.core` | **6.0.0** | provided | BundleActivator interface — supplied by OSGi runtime |
| `maven-compiler-plugin` | **3.8.1** | plugin | Java compilation |

---

## Dependency Criticality Assessment

```
                    ┌─────────────────────────────────────┐
                    │       CRITICAL (blocks all I/O)     │
                    │  Apache HttpClient 3.1              │
                    │  DOM (javax.xml.parsers / w3c.dom)  │
                    └────────────────┬────────────────────┘
                                     │
                    ┌────────────────┴────────────────────┐
                    │       MEDIUM (logging/framework)    │
                    │  commons-logging 1.2               │
                    │  OSGi Core 6.0.0                   │
                    └────────────────┬────────────────────┘
                                     │
                    ┌────────────────┴────────────────────┐
                    │       LOW (dead code / unused)      │
                    │  Jedis 2.9.0 (not connected)        │
                    │  jaxws-api 2.3.1 (MANIFEST only)    │
                    │  maven-compiler-plugin 3.8.1         │
                    └─────────────────────────────────────┘
```

---

## Cross-Bundle Dependencies

| Aspect | Status | Risk |
|--------|--------|------|
| Runtime inter-bundle dependency | **None** | Low — bundles are independent |
| Shared base class (`PolicyHandler`) | Duplicated in both modules (same package, different source paths) | Medium — classpath conflict if loaded in same classloader |
| Shared utility pattern (`PolicyXmlReader`) | Duplicated (copy-paste with differences) | Low — no actual sharing |
| Shared external dependencies | Both use HttpClient 3.1, commons-logging, OSGi | Low — provided by gateway runtime |

---

## Transitive Dependencies (estimated for HttpClient 3.1)

```
commons-httpclient:3.1
  ├── commons-logging:1.0.4 (conflicts with declared 1.2)
  └── commons-codec:1.2

jedis:2.9.0
  └── commons-pool2:2.4.2
```

> **Note**: Transitive dependency versions are estimated based on known HttpClient 3.1 and Jedis 2.9.0 dependency trees. Actual resolved versions depend on Maven conflict resolution.
