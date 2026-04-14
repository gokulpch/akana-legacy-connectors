# Outdated Components — Detailed Analysis

> **Back to**: [README](../README.md) · [Technical Debt Report](../technical-debt-report.md) · **Related**: [Summary](summary.md) · [Remediation Plan](remediation-plan.md) · [Dependencies](../architecture/dependencies.md)

---

## 🔴 High Severity — EOL/Deprecated

### 1. Java 8 Runtime (source/target 1.8)
- **Declared in**: `pom.xml` → `<maven.compiler.source>1.8</maven.compiler.source>`, `<maven.compiler.target>1.8</maven.compiler.target>`
- **Also in**: `maven-compiler-plugin` configuration `<source>1.8</source>` `<target>1.8</target>`
- **Status**: Oracle commercial support ended January 2019; community builds (Adoptium, Corretto) provide extended support but Java 8 is increasingly incompatible with modern libraries
- **Impact**: Blocks use of modern language features (records, sealed classes, pattern matching, virtual threads), blocks adoption of libraries requiring Java 11+, growing security risk
- **Upgrade path**: Java 17 LTS (stable, widely supported) or Java 21 LTS (latest)

### 2. Apache Commons HttpClient 3.1
- **Declared in**: `pom.xml` → `<httpclient.version>3.1</httpclient.version>`
- **Used by**: `SessionHandleClient`, `CatalogSoapClient` (catalog-sync); `LegacyFetchClient` (provider-fetch)
- **Status**: **End-of-life since 2007**. The entire `commons-httpclient` project was replaced by Apache HttpComponents (HttpClient 4.x, then 5.x). No security patches since 2007.
- **Impact**: Critical runtime dependency — all outbound HTTP calls use this library. Known vulnerabilities. No HTTP/2 support, no async, no connection pooling improvements.
- **Upgrade path**: Apache HttpClient 5.x or Java 11+ `java.net.http.HttpClient` (built-in)

### 3. javax.xml.ws (JAX-WS API) 2.3.1
- **Declared in**: `pom.xml` → `<jaxws-api.version>2.3.1</jaxws-api.version>`
- **Used by**: catalog-sync connector (MANIFEST.MF imports `javax.xml.ws`, `javax.xml.ws.handler`, `javax.xml.ws.soap`)
- **Status**: `javax.*` namespace deprecated and removed in Jakarta EE 9+. Replaced by `jakarta.xml.ws`.
- **Impact**: Incompatible with modern application servers (Jakarta EE 10+). However, this import is in MANIFEST.MF only — no direct Java code usage found.
- **Upgrade path**: `jakarta.xml.ws-api` 4.0+ (if needed) or remove if unused

---

## 🟡 Medium Severity — Outdated Runtime Dependencies

### 4. Jedis 2.9.0
- **Declared in**: `pom.xml` → `<jedis.version>2.9.0</jedis.version>`
- **Used by**: `IpBoundQuotaCache` (provider-fetch) — imported but NOT connected
- **Status**: Outdated. Current version: Jedis 5.x. Jedis 2.x lacks connection pooling improvements, Sentinel support, and SSL fixes.
- **Impact**: Low immediate impact (not connected), but upgrade needed if Redis integration is activated
- **Upgrade path**: Jedis 5.x or Lettuce (Spring-preferred Redis client)

### 5. Commons Logging 1.2
- **Declared in**: `pom.xml` → `<commons-logging.version>1.2</commons-logging.version>`
- **Used by**: `HandleCursorCache` (catalog-sync) via `org.apache.commons.logging.Log`/`LogFactory`; imported in both MANIFEST.MF files
- **Status**: Current version is 1.3.x. The broader recommendation is to migrate to SLF4J.
- **Impact**: No structured logging support, no MDC/NDC, limited configuration
- **Upgrade path**: SLF4J 2.x + Logback (or Log4j2)

### 6. OSGi Core 6.0.0
- **Declared in**: Both module `pom.xml` files → `<version>6.0.0</version>` (provided scope)
- **Used by**: `BundleActivator` in both modules
- **Status**: Outdated. Current: OSGi Core 8.0+. However, as a provided-scope dependency (supplied by the Akana container), the version may be dictated by the deployment environment.
- **Impact**: Limited direct impact — the BundleActivator interface hasn't changed significantly. Bigger question is whether OSGi is the right container model going forward.
- **Upgrade path**: Update to OSGi 8.0 if staying on OSGi, or migrate to Spring Boot / CDI

---

## 🟢 Low Severity — Dev/Build Tooling

### 7. maven-compiler-plugin 3.8.1
- **Declared in**: `pom.xml` → `<version>3.8.1</version>`
- **Status**: Current version: 3.13+. Version 3.8.1 lacks support for `--release` flag (Java 9+) and newer compiler features.
- **Impact**: Blocks Java 17+ compilation without manual configuration
- **Upgrade path**: maven-compiler-plugin 3.13+ with `<release>17</release>` (replaces source/target)

---

## JDK Built-in APIs (Outdated Usage)

| API | Usage | Modern Alternative |
|-----|-------|-------------------|
| `java.text.SimpleDateFormat` | `IsoExpiryParser` — ISO-8601 parsing | `java.time.Instant.parse()` or `DateTimeFormatter.ISO_INSTANT` |
| `java.util.Date` | `IsoExpiryParser` — timestamp comparison | `java.time.Instant` |
| `javax.xml.parsers.DocumentBuilderFactory` | Both `PolicyXmlReader` classes, `CatalogSoapClient` | StAX (`XMLStreamReader`) or JAXB for structured binding |
| `org.w3c.dom.Document/Element/NodeList` | DOM tree navigation throughout | StAX or JAXB |
| `java.util.HashMap` (raw type) | `HandleCursorCache`, `IpBoundQuotaCache` | `HashMap<K,V>` with proper generics, or `ConcurrentHashMap` |
| `java.util.StringBuffer` | All model toString(), SOAP envelope, JSON body, URL construction | `StringBuilder` (unsynchronized, faster) |
