# Remediation Plan — Prioritized Action Items

> **Back to**: [README](../README.md) · [Technical Debt Report](../technical-debt-report.md) · **Related**: [Summary](summary.md) · [Outdated Components](outdated-components.md) · [Component Order](../migration/component-order.md)

---

## Priority 1: EOL/Deprecated Runtimes (High Severity)

### Action 1.1: Upgrade Java to 17 or 21 LTS
- **Current**: Java 1.8 (source/target in pom.xml)
- **Target**: Java 17 LTS (stable) or Java 21 LTS (latest)
- **Changes required**:
  - Update `pom.xml`: `<maven.compiler.source>17</maven.compiler.source>`, `<maven.compiler.target>17</maven.compiler.target>` (or use `<release>17</release>`)
  - Update `maven-compiler-plugin` to 3.13+
  - Replace deprecated constructors: `new Long(x)` → `Long.valueOf(x)`, `new Byte(x)` → `Byte.valueOf(x)`
  - Replace `StringBuffer` → `StringBuilder` throughout
  - Replace `SimpleDateFormat` → `java.time.format.DateTimeFormatter`
  - Replace `Date` → `java.time.Instant`
  - Add generics to raw types
  - Migrate `javax.*` imports to `jakarta.*` if targeting Jakarta EE compatibility
- **Invariant risk**: Low — language-level changes don't affect business logic
- **Complexity**: Medium — systematic but extensive changes across all classes

### Action 1.2: Replace Apache HttpClient 3.1
- **Current**: `commons-httpclient:commons-httpclient:3.1`
- **Target**: Java 11+ `java.net.http.HttpClient` (preferred, zero dependency) or Apache HttpClient 5.x
- **Changes required**:
  - Replace `HttpClient`, `PostMethod`, `PutMethod`, `StringRequestEntity` with modern equivalents
  - Replace `post.getResponseBodyAsStream()` with `HttpResponse<InputStream>`
  - Update connection management (modern clients handle pooling automatically)
  - Update both MANIFEST.MF files to remove `org.apache.commons.httpclient` imports
- **Invariant risk**: Medium — must preserve exact request/response wire format for INV-CS-01, INV-PF-01
- **Complexity**: Medium — 4 client classes need rewriting, but patterns are repetitive

### Action 1.3: Migrate javax.xml.ws → jakarta.xml.ws
- **Current**: `javax.xml.ws:jaxws-api:2.3.1`
- **Target**: Remove if unused in application code (only in MANIFEST.MF imports), or replace with `jakarta.xml.ws-api:4.0+`
- **Changes required**:
  - Verify no direct Java usage of JAX-WS API classes
  - Remove from pom.xml dependency
  - Remove from catalog-sync MANIFEST.MF `Import-Package`
- **Invariant risk**: Low — currently imported but not directly used in Java code
- **Complexity**: Low — primarily a configuration change

---

## Priority 2: Outdated Runtime Dependencies (Medium Severity)

### Action 2.1: Replace Commons Logging with SLF4J
- **Current**: `commons-logging:commons-logging:1.2`
- **Target**: SLF4J 2.x + Logback (or Log4j2)
- **Changes required**:
  - Replace `org.apache.commons.logging.Log/LogFactory` with `org.slf4j.Logger/LoggerFactory`
  - Replace all `System.out.println` calls with appropriate log levels (`logger.info()`, `logger.debug()`, `logger.error()`)
  - Add `logback-classic` or `log4j-slf4j2-impl` as runtime dependency
  - Add `logback.xml` or `log4j2.xml` configuration
  - Update both MANIFEST.MF files
- **Invariant risk**: Low — logging changes don't affect business logic
- **Complexity**: Medium — 50+ System.out.println replacements, but mechanical

### Action 2.2: Upgrade Jedis or Remove
- **Current**: `redis.clients:jedis:2.9.0` (imported but not connected)
- **Target**: Jedis 5.x (if Redis needed) or remove entirely
- **Changes required**:
  - If keeping: update version, modernize `JedisPool` configuration, implement actual Redis connection
  - If removing: delete Jedis dependency, remove `demonstrateJedisShape()` method, remove redis config from config.properties, remove `redis.clients.jedis` from MANIFEST.MF
- **Invariant risk**: Low (INV-PF-05 — Jedis is dead code)
- **Complexity**: Low

---

## Priority 3: Code Quality and Architecture (Low Severity)

### Action 3.1: Add Test Coverage
- **Changes**: Create `src/test/java/` in both modules; add JUnit 5 + Mockito dependencies; write tests for all 12 invariants
- **Key tests**: cache cascade, dual shape, rolling window quota, ISO parsing, responseCode success, cross-layer configuration
- **See**: [Test Specifications](../migration/test-specifications.md)

### Action 3.2: Replace Crude JSON Parsing
- **Changes**: Add Jackson or Gson dependency; replace `indexOf`-based parsing with proper JSON binding
- **Invariant risk**: Medium — must preserve exact field names (`handle`, `expires_in`, `cacheKey`, `expiresIn`)

### Action 3.3: Replace DOM with StAX or JAXB
- **Changes**: Replace `DocumentBuilderFactory` + DOM tree navigation with StAX streaming or JAXB binding
- **Invariant risk**: Medium — must preserve exact namespace/element/attribute names for INV-X-01

### Action 3.4: Modernize Cache Implementation
- **Changes**: Replace hand-rolled `HashMap` caches with Caffeine (local) or Redis (distributed)
- **Invariant risk**: High — must preserve cache cascade behavior (INV-CS-04) and rolling window semantics (INV-PF-03)

### Action 3.5: Implement Retry Logic
- **Changes**: Read `lg:retry` configuration from WS-Policy XML; implement retry with backoff for transient HTTP failures
- **Invariant risk**: Low — additive functionality

### Action 3.6: Fix ISO-8601 Parsing Bug
- **Changes**: Replace `SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSSZ")` with `java.time.Instant.parse()` or `DateTimeFormatter.ISO_INSTANT`
- **Invariant risk**: Medium — INV-PF-04 currently has a known bug; fixing it changes behavior (cached responses will no longer always be treated as expired)
