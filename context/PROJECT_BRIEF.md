# Akana Legacy Connectors — Project Brief

**NOT FOR PRODUCTION — Synthetic Demo Asset for AWS Transform Custom (ATX)**

---

## Purpose

This repository contains two mock Akana OSGi custom connector bundles built for a live ATX sales demo with a customer. The codebase is **never deployed**. It exists solely for ATX to ingest, comprehend, and modernize in real-time during the showcase.

The connectors mimic the structure, patterns, and technical debt of an actual on-prem Akana API gateway platform while containing **no authentication code** and **no real business logic**.

---

## Akana Platform Context

- **Scale**: 13 clusters, 2,000+ production APIs, 17M avg / 23.94M peak daily calls
- **Protocols**: 85% REST, 15% SOAP, payloads up to 25MB
- **Custom connectors**: 32 bespoke Java OSGi bundles (we model structural patterns, not specific named connectors)
- **Target state**: Vendor-neutral modern Java REST (NO API Gateway / KONG coupling)
- **Artifact shape**: OSGi bundle, MANIFEST.MF, WS-Policy XML, WSDL/XSD, Akana deployment XML, bundle descriptor XML, config.properties

---

## Connector Descriptions

### 1. Catalog Sync Connector
Originally an auth flow; re-skinned as a catalog data flow. Implements a chained REST→SOAP handle-fetch pattern with parent-child cache cascade.

### 2. Provider Fetch Connector
Originally an IP-bound rate-limited token cache; re-skinned as a provider data fetch with dual request shapes (PUT + POST) and per-IP rolling-window quotas.

---

## Invariant Catalog (12 Total)

Every invariant MUST appear in file headers, MUST be encoded in code/XML, and MUST be detectable by ATX during comprehension.

### Catalog Sync Connector (INV-CS-01 through INV-CS-05)

- **INV-CS-01**: Chained two-step call — REST handle fetch, then SOAP `startCatalogSessionWithHandle` using that handle.
- **INV-CS-02**: Response envelope success condition: `responseCode == 0`. Field name MUST be exactly "responseCode" in Java and XSD.
- **INV-CS-03**: Response envelope MUST also carry fields: "locale", "newAlert", "handle" (exact names).
- **INV-CS-04**: Parent-child TTL cascade. Session handle (TTL = Tparent). Paged cursor (TTL = Tchild < Tparent). When parent expires OR is force-evicted, all child cursors derived from it MUST be invalidated immediately.
- **INV-CS-05**: Hand-rolled in-memory cache (no external lib). Synchronized blocks, `HashMap<String, Entry>`. Cascade behavior must be obvious for ATX to preserve when modernizing.

### Provider Fetch Connector (INV-PF-01 through INV-PF-05)

- **INV-PF-01**: Two coexisting request shapes for the same logical fetch:
  - **A** — PUT with query parameters (account, region, brandID)
  - **B** — POST with JSON body (same logical fields)
- **INV-PF-02**: Per-IP fetch quota: max N per IP per 24h rolling window (default N=24). Counter MUST be IP-keyed.
- **INV-PF-03**: Rolling window, NOT calendar day. Track timestamps, evict entries older than 24h.
- **INV-PF-04**: Response carries ISO-8601 timestamp `expiresIn` (e.g. "2026-04-20T13:13:15.686Z"). Parsing MUST use `SimpleDateFormat` with format string `"yyyy-MM-dd'T'HH:mm:ss.SSSZ"` — this format has a known Z-handling bug. Keep the bug for ATX to fix.
- **INV-PF-05**: Cache references Jedis 2.x in imports + a `JedisPool` field (no actual connection). Shape of `jedis.get/setex` calls must appear for ATX reasoning.

### Cross-Cutting (INV-X-01, INV-X-02)

- **INV-X-01**: Every policy handler reads a timeout value from its WS-Policy XML at startup via DOM parsing. Java + XML must agree on element name and units.
- **INV-X-02**: Every connector ships a fault-mapping rule declared in its WS-Policy XML and enforced in its Java handler.

---

## Legacy Smell Catalog (4 Categories)

Every Java file MUST exhibit multiple smells. Tag in file headers.

### LANGUAGE
- Java 8 only
- Raw types
- Anonymous inner classes
- `StringBuffer` (not `StringBuilder`)
- Manual null checks
- Verbose try/catch/finally
- `Date` + `Calendar` + `SimpleDateFormat`

### LIBRARIES
- Apache HttpClient 3.1
- commons-logging
- `javax.xml.ws` hand-wired JAX-WS
- DOM via `org.w3c.dom`
- `javax.*` (never `jakarta.*`)
- Jedis 2.9.0

### PATTERNS
- Hardcoded endpoints in `.properties`
- Hand-rolled synchronized caches
- `Thread.sleep` retry loops
- `System.out.println` audit
- NO tests

### SCAFFOLDING
- `BundleActivator` stub
- Fictional `com.akana.policy.PolicyHandler` base
- Service registration via `bundle-descriptor.xml`

---

## Rules of Engagement

1. Every Java/XML file starts with a header listing: Bundle name, file path, applicable invariants, applicable smells.
2. NEVER introduce: `jakarta.*`, JUnit, Spring, Spring Boot, real auth code, real Redis connections, real network calls, tests.
3. NEVER invent new invariants or drop existing ones.
4. Work in PHASES. Stop at the end of each phase.
5. Run `javac` syntax checks and `mvn -q -DskipTests compile` after file creation.

---

**End of Brief**
