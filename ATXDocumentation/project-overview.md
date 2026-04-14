# Project Overview — Akana Legacy Connectors

> **Back to**: [README](README.md) · **Related**: [System Overview](architecture/system-overview.md) · [Components](architecture/components.md)

---

## Executive Summary

This repository contains two custom **Akana API Gateway connectors** built as OSGi Java bundles. Each connector acts as a policy handler within the Akana platform, intercepting gateway traffic and orchestrating calls to external provider APIs. The connectors are tightly coupled across Java business logic and XML scaffolding (WS-Policy, WSDL, XSD, OSGi MANIFEST.MF, Akana deployment/bundle descriptors) — XML declares configuration that Java reads at runtime via DOM parsing.

**This is a synthetic demo asset (NOT FOR PRODUCTION)** created to showcase ATX analysis capabilities. All endpoints, credentials, and provider APIs are fictional.

---

## Repository Structure

```
akana-legacy-connectors/
├── pom.xml                          # Parent POM — dependency management, compiler settings
├── config.yaml                      # ATX configuration
├── README.md                        # Original project readme
├── catalog-sync-connector/          # Module 1: Catalog synchronization
│   ├── pom.xml
│   └── src/main/
│       ├── java/
│       │   ├── com/acme/demo/akana/catalog/
│       │   │   ├── BundleActivator.java           [OSGi lifecycle]
│       │   │   ├── CatalogSyncPolicyHandler.java  [Main handler — INV-CS-*]
│       │   │   ├── cache/
│       │   │   │   └── HandleCursorCache.java     [Parent-child cache — INV-CS-04/05]
│       │   │   ├── client/
│       │   │   │   ├── CatalogSoapClient.java     [SOAP client — INV-CS-01/02/03]
│       │   │   │   └── SessionHandleClient.java   [REST client — INV-CS-01]
│       │   │   ├── model/
│       │   │   │   ├── CatalogCursor.java         [Paged cursor model]
│       │   │   │   ├── CatalogResponse.java       [SOAP response — INV-CS-02/03]
│       │   │   │   └── SessionHandle.java         [Session handle model]
│       │   │   └── util/
│       │   │       └── PolicyXmlReader.java        [WS-Policy DOM reader — INV-X-01]
│       │   └── com/akana/policy/
│       │       └── PolicyHandler.java             [Fictional base class stub]
│       └── resources/
│           ├── META-INF/MANIFEST.MF               [OSGi bundle manifest]
│           ├── akana/
│           │   ├── bundle-descriptor.xml          [OSGi service registration]
│           │   ├── deployment.xml                 [Akana deployment descriptor]
│           │   ├── policy/catalog-sync.xml        [WS-Policy configuration — INV-X-01/02]
│           │   └── service/
│           │       ├── catalog.wsdl               [SOAP contract — INV-CS-01]
│           │       └── catalog.xsd                [XML schema — INV-CS-02/03]
│           └── config.properties                  [Hardcoded endpoints/credentials]
│
└── provider-fetch-connector/        # Module 2: Provider data fetch
    ├── pom.xml
    └── src/main/
        ├── java/
        │   ├── akana/policy/
        │   │   └── PolicyHandler.java             [Fictional base class stub (different pkg!)]
        │   └── com/acme/demo/akana/fetch/
        │       ├── BundleActivator.java           [OSGi lifecycle]
        │       ├── FetchPolicyHandler.java        [Main handler — INV-PF-*]
        │       ├── IpBoundQuotaCache.java         [IP quota cache — INV-PF-02/03/05]
        │       ├── IsoExpiryParser.java           [ISO-8601 parser — INV-PF-04 (KNOWN BUG)]
        │       ├── LegacyFetchClient.java         [HTTP client — INV-PF-01/04]
        │       ├── model/
        │       │   ├── FetchRequest.java          [Request model — INV-PF-01]
        │       │   └── FetchResponse.java         [Response model — INV-PF-04]
        │       └── util/
        │           └── PolicyXmlReader.java        [WS-Policy DOM reader — INV-X-01]
        └── resources/
            ├── META-INF/MANIFEST.MF               [OSGi bundle manifest]
            ├── akana/
            │   ├── bundle-descriptor.xml          [OSGi service registration]
            │   ├── deployment.xml                 [Akana deployment descriptor]
            │   ├── policy/provider-fetch.xml      [WS-Policy configuration — INV-X-01/02]
            │   └── service/
            │       └── fetch-rest.xml             [REST service descriptor — INV-PF-01]
            └── config.properties                  [Hardcoded endpoints/Jedis config]
```

---

## Technology Stack

| Category | Technology | Version | Status |
|----------|-----------|---------|--------|
| **Language** | Java | 1.8 (source/target) | **EOL** — last public update Jan 2019 (Oracle), Community support varies |
| **Build Tool** | Apache Maven | (wrapper not included) | — |
| **Build Plugin** | maven-compiler-plugin | 3.8.1 | Outdated (current: 3.13+) |
| **OSGi** | OSGi Core | 6.0.0 | Provided scope |
| **HTTP Client** | Apache Commons HttpClient | 3.1 | **EOL since 2007** — replaced by Apache HttpComponents 4.x/5.x |
| **Logging** | Commons Logging | 1.2 | Outdated (current: 1.3+) — prefer SLF4J |
| **JAX-WS** | javax.xml.ws API | 2.3.1 | **Deprecated** — replaced by jakarta.xml.ws in Jakarta EE 9+ |
| **Redis** | Jedis | 2.9.0 | Outdated (current: 5.x) — imported but not connected |
| **XML Parsing** | DOM (org.w3c.dom) | JDK built-in | Legacy — verbose, prefer StAX or JAXB |

---

## Module Summary

### catalog-sync-connector
- **Purpose**: Orchestrates a two-step chained call (REST → SOAP) to synchronize catalog data from an external provider
- **Java Classes**: 10 (1 activator, 1 handler, 1 cache, 2 clients, 3 models, 1 util, 1 stub)
- **Lines of Code**: 1,581 total (1,260 Java, 321 XML/resources)
- **Key Invariants**: INV-CS-01 through INV-CS-05, INV-X-01, INV-X-02
- **Protocol**: REST POST (form-urlencoded) → SOAP POST (XML envelope)

### provider-fetch-connector
- **Purpose**: Fetches provider data using dual HTTP verb shapes (PUT/POST) with IP-bound quota enforcement
- **Java Classes**: 9 (1 activator, 1 handler, 1 cache, 1 client, 1 parser, 2 models, 1 util, 1 stub)
- **Lines of Code**: 1,202 total (921 Java, 281 XML/resources)
- **Key Invariants**: INV-PF-01 through INV-PF-05, INV-X-01, INV-X-02
- **Protocol**: REST PUT (query params) or REST POST (JSON body) — configurable

---

## File Inventory

### Java Classes (19 total)

| # | Module | Class | Package | Role | LOC |
|---|--------|-------|---------|------|-----|
| 1 | catalog-sync | BundleActivator | com.acme.demo.catalog | OSGi lifecycle | 53 |
| 2 | catalog-sync | CatalogSyncPolicyHandler | com.acme.demo.catalog | Main handler | 152 |
| 3 | catalog-sync | HandleCursorCache | com.acme.demo.catalog.cache | Parent-child cache | 172 |
| 4 | catalog-sync | CatalogSoapClient | com.acme.demo.catalog.client | SOAP client | 231 |
| 5 | catalog-sync | SessionHandleClient | com.acme.demo.catalog.client | REST client | 160 |
| 6 | catalog-sync | CatalogCursor | com.acme.demo.catalog.model | Cursor model | 90 |
| 7 | catalog-sync | CatalogResponse | com.acme.demo.catalog.model | Response model | 101 |
| 8 | catalog-sync | SessionHandle | com.acme.demo.catalog.model | Handle model | 68 |
| 9 | catalog-sync | PolicyXmlReader | com.acme.demo.catalog.util | WS-Policy reader | 137 |
| 10 | catalog-sync | PolicyHandler | com.akana.policy | Base class stub | 39 |
| 11 | provider-fetch | BundleActivator | com.acme.demo.fetch | OSGi lifecycle | 53 |
| 12 | provider-fetch | FetchPolicyHandler | com.acme.demo.fetch | Main handler | 160 |
| 13 | provider-fetch | IpBoundQuotaCache | com.acme.demo.fetch | IP quota cache | 151 |
| 14 | provider-fetch | IsoExpiryParser | com.acme.demo.fetch | ISO-8601 parser | 67 |
| 15 | provider-fetch | LegacyFetchClient | com.acme.demo.fetch | HTTP client | 211 |
| 16 | provider-fetch | FetchRequest | com.acme.demo.fetch.model | Request model | 62 |
| 17 | provider-fetch | FetchResponse | com.acme.demo.fetch.model | Response model | 66 |
| 18 | provider-fetch | PolicyXmlReader | com.acme.demo.fetch.util | WS-Policy reader | 112 |
| 19 | provider-fetch | PolicyHandler | com.akana.policy | Base class stub | 39 |

### XML/Resource Files (16 total)

| # | Module | File | Role |
|---|--------|------|------|
| 1 | parent | pom.xml | Parent POM — dependency management |
| 2 | catalog-sync | pom.xml | Module build descriptor |
| 3 | catalog-sync | MANIFEST.MF | OSGi bundle manifest |
| 4 | catalog-sync | bundle-descriptor.xml | OSGi service registration |
| 5 | catalog-sync | deployment.xml | Akana deployment descriptor |
| 6 | catalog-sync | catalog-sync.xml | WS-Policy configuration |
| 7 | catalog-sync | catalog.wsdl | SOAP contract |
| 8 | catalog-sync | catalog.xsd | XML schema |
| 9 | catalog-sync | config.properties | Endpoint/credential config |
| 10 | provider-fetch | pom.xml | Module build descriptor |
| 11 | provider-fetch | MANIFEST.MF | OSGi bundle manifest |
| 12 | provider-fetch | bundle-descriptor.xml | OSGi service registration |
| 13 | provider-fetch | deployment.xml | Akana deployment descriptor |
| 14 | provider-fetch | provider-fetch.xml | WS-Policy configuration |
| 15 | provider-fetch | fetch-rest.xml | REST service descriptor |
| 16 | provider-fetch | config.properties | Endpoint/Redis config |
