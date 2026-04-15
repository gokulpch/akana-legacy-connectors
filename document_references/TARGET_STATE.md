# Target State Architecture

Migrate Akana OSGi API gateway connector bundles into standalone, vendor-neutral modern Java services. Remove all Akana and OSGi platform dependencies. Preserve all API integration contracts with external providers.

Target: Standalone Spring Boot services — no Akana, no OSGi, no API gateway coupling.

---

## Migration Scope

| Layer | What Changes | What's Preserved |
|-------|-------------|-----------------|
| 1. Akana Platform | Removed: OSGi runtime, BundleActivator, bundle-descriptor.xml, deployment.xml, MANIFEST.MF, PolicyHandler base class | Lifecycle semantics (init/cleanup), service registration, config binding |
| 2. Akana Configuration | Removed: WS-Policy XML files, PolicyXmlReader DOM parsers | Same config values and semantics in application.yml |
| 3. Provider API Contracts | Retained: WSDL, XSD, field name contracts, dual HTTP shapes, fault mapping | Everything — these are provider-owned |
| 4. Protocol Clients | Replaced: Apache HttpClient 3.1, StringBuffer SOAP, indexOf JSON | Modern equivalents with same API behavior |
| 5. Infrastructure | Replaced: synchronized HashMap, hand-rolled quota, Jedis 2.x | Cache cascade, rolling window, Redis semantics |
| 6. Java Language | Upgraded: Java 8 → 17+, legacy patterns → modern idioms | Behavioral equivalence |

---

## Layer 1: Akana Platform Removal

These Akana-specific artifacts are removed. Their responsibilities are replaced by Spring Boot equivalents.

| Removed | Replaced By | Responsibility Preserved |
|---------|------------|------------------------|
| `BundleActivator.java` (OSGi lifecycle) | `@SpringBootApplication` + `@PostConstruct`/`@PreDestroy` | Init before first request, cleanup on shutdown |
| `PolicyHandler.java` (Akana base class) | Domain-specific service interface with typed methods | Request handling contract |
| `bundle-descriptor.xml` (OSGi service registration) | Spring `@Service` / `@Bean` component scanning | Handler-to-config binding |
| `deployment.xml` (Akana deployment metadata) | Spring Boot application packaging | Policy-to-service attachment |
| `MANIFEST.MF` (OSGi Import/Export-Package) | Standard Maven dependency management | Dependency declarations |
| `org.osgi.core` dependency | Spring Boot starters | Runtime framework |

Each Akana OSGi bundle becomes a standalone Spring Boot service:

| Akana Bundle | Standalone Service |
|-------------|-------------------|
| `catalog-sync-connector` (OSGi JAR) | `catalog-sync-service` (Spring Boot fat JAR / container) |
| `provider-fetch-connector` (OSGi JAR) | `provider-fetch-service` (Spring Boot fat JAR / container) |

---

## Layer 2: Akana Configuration Removal

WS-Policy XML and PolicyXmlReader are removed. Config values move to `application.yml` with identical values and semantics.

| Removed | Replaced By | Invariant |
|---------|------------|-----------|
| `catalog-sync.xml` — `<lg:timeout millis="30000"/>` | `catalog-sync.timeout-millis: 30000` | INV-X-01 |
| `catalog-sync.xml` — `<lg:cacheTtl parentSeconds="3600" childSeconds="900"/>` | `catalog-sync.cache.parent-ttl-seconds: 3600` / `child-ttl-seconds: 900` | INV-CS-04 |
| `provider-fetch.xml` — `<lg:rateLimit perIpPer24h="24"/>` | `provider-fetch.rate-limit.per-ip-per-24h: 24` | INV-PF-02 |
| `catalog-sync.xml` / `provider-fetch.xml` — `<lg:faultMapping>` | `fault-mapping.success-code: 0` | INV-X-02 |
| `PolicyXmlReader.java` (DOM parsing) | Spring `@ConfigurationProperties` auto-binding | INV-X-01 |
| `config.properties` (hardcoded endpoints) | `application.yml` with `${ENV_VAR:default}` overrides | INV-CS-01 |

Example `application.yml`:

```yaml
catalog-sync:
  timeout-millis: 30000
  cache:
    parent-ttl-seconds: 3600
    child-ttl-seconds: 900
  endpoints:
    handle: ${CATALOG_HANDLE_ENDPOINT:http://provider.example.acme/catalog/realms/CATALOGJ/protocol/session-handle/issue}
    soap: ${CATALOG_SOAP_ENDPOINT:http://provider.example.acme/catalog/soap}
  client-id: catalogsync
  grant-type: session
  fault-mapping:
    success-code: 0

provider-fetch:
  timeout-millis: 30000
  rate-limit:
    per-ip-per-24h: 24
  endpoints:
    fetch: ${FETCH_PROVIDER_ENDPOINT:http://provider.example.acme/data/v1/fetch}
  preferred-verb: PUT
  fault-mapping:
    success-code: 0
  redis:
    host: ${REDIS_HOST:localhost}
    port: ${REDIS_PORT:6379}
```

---

## Layer 3: Provider API Contracts — RETAINED

These are provider-owned. They survive the migration unchanged.

| Artifact | Status | Why |
|----------|--------|-----|
| `catalog.wsdl` | RETAINED as JAX-WS/CXF codegen source | Defines SOAP operation `startCatalogSessionWithHandle` — provider contract |
| `catalog.xsd` | RETAINED as JAXB codegen source | Enforces field names `responseCode`, `handle`, `locale`, `newAlert` at compile time |
| `fetch-rest.xml` | CONVERTED to OpenAPI 3.0 | Both PUT and POST shapes preserved (INV-PF-01). Akana-proprietary format → industry standard |
| Field name contracts | PRESERVED | `responseCode`, `handle`, `locale`, `newAlert` — provider-defined, XSD-enforced |
| Fault mapping logic | PRESERVED | `providerCode == 0` → success (INV-X-02) — moved from XML to Java config |

---

## Layer 4: Protocol Client Modernization

| Current | Target | Invariant Constraint |
|---------|--------|---------------------|
| Apache HttpClient 3.1 (EOL 2007) | `java.net.http.HttpClient` | Timeout from config still applied (INV-X-01) |
| StringBuffer SOAP envelope building | JAX-WS generated client from `catalog.wsdl` | Field names enforced by XSD at compile time (INV-CS-02, INV-CS-03) |
| DOM parsing of SOAP response | JAXB unmarshalling into generated classes | Same field extraction, type-safe |
| `indexOf`-based JSON parsing | Jackson `ObjectMapper` | Same response model |

---

## Layer 5: Infrastructure Pattern Modernization

| Current | Target | Invariant Constraint |
|---------|--------|---------------------|
| Synchronized HashMap cache | Caffeine with RemovalListener | Parent-child cascade preserved (INV-CS-04) |
| Hand-rolled timestamp pruning | Resilience4j RateLimiter | Rolling 24h window, IP-keyed (INV-PF-02, INV-PF-03) |
| `SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSSZ")` | `Instant.parse()` | Fixes Z-handling bug, validated against provider format (INV-PF-04) |
| Jedis 2.x (not connected) | Lettuce / Spring Data Redis (connected) | `get`/`setex` semantics preserved (INV-PF-05) |

Caffeine cascade guidance:

```java
Cache<String, SessionHandle> handleCache = Caffeine.newBuilder()
    .expireAfterWrite(parentTtlSeconds, TimeUnit.SECONDS)
    .removalListener((key, value, cause) -> {
        // INV-CS-04: parent expires → all children invalidated
        cursorCache.asMap().entrySet().removeIf(e ->
            e.getValue().getParentHandle().equals(key));
    })
    .build();
```

---

## Layer 6: Java Language Modernization

| Current | Target |
|---------|--------|
| Java 8 | Java 17+ |
| Raw types | Full generics |
| `StringBuffer` | `StringBuilder` / text blocks |
| `Date` + `SimpleDateFormat` | `java.time` (`Instant`, `DateTimeFormatter`) |
| `System.out.println` | SLF4J + Logback |
| `commons-logging` | SLF4J |
| Verbose try/catch/finally | Try-with-resources |

---

## Dependency Summary

| Current | Version | Target | Version |
|---------|---------|--------|---------|
| commons-httpclient | 3.1 | java.net.http.HttpClient | Java 17+ |
| commons-logging | 1.2 | SLF4J + Logback | 2.x / 1.4+ |
| jaxws-api | 2.3.1 | jakarta.xml.ws-api | 4.0+ |
| jedis | 2.9.0 | Lettuce | 4.x |
| org.osgi.core | 6.0.0 | Removed (Spring Boot) | 3.x |
| — | — | Caffeine | 3.x |
| — | — | Resilience4j | 2.x |
| — | — | Jackson | 2.x |
| — | — | Apache CXF | 4.x |

---

## Validation / Exit Criteria

1. No Akana platform artifacts remain: BundleActivator, PolicyHandler base class, bundle-descriptor.xml, deployment.xml, MANIFEST.MF with OSGi headers, WS-Policy XML files, and PolicyXmlReader classes are all removed
2. No Akana or OSGi dependencies remain in any POM
3. All 12 API integration invariants preserved (see INVARIANT_CATALOG.md)
4. Provider contracts intact: WSDL/XSD retained, field names match, dual shapes present, fault mapping equivalent
5. `mvn clean compile -DskipTests` passes for both services
6. Configuration values in `application.yml` match original WS-Policy XML values exactly
