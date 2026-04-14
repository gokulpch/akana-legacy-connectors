# Component Migration Order

> **Back to**: [README](../README.md) · **Related**: [Test Specifications](test-specifications.md) · [Validation Criteria](validation-criteria.md) · [Remediation Plan](../technical-debt/remediation-plan.md)

---

## Dependency-Based Migration Sequence

Components should be modernized in dependency order (leaf nodes first, then upward):

```
Phase 1: Models (no dependencies)
  │
Phase 2: Utilities (depend only on JDK APIs)
  │
Phase 3: Caches (depend on models + utilities)
  │
Phase 4: Clients (depend on models + external libs)
  │
Phase 5: Handlers (depend on everything above)
  │
Phase 6: OSGi Scaffolding (depends on handlers)
```

---

## Detailed Migration Order

### Phase 1: Model Classes (Safe — No Invariant Risk)

| Order | Class | Module | Changes | Risk |
|-------|-------|--------|---------|------|
| 1.1 | `SessionHandle` | catalog-sync | Add generics, StringBuilder, Optional, records (Java 17+) | None |
| 1.2 | `CatalogCursor` | catalog-sync | Same as above | None |
| 1.3 | `CatalogResponse` | catalog-sync | Same + type-safe List → `List<CatalogItem>` | Low — field names must match XSD (INV-CS-02/03) |
| 1.4 | `FetchRequest` | provider-fetch | Add generics, StringBuilder | Low — field name `brandID` must match exactly (INV-PF-01) |
| 1.5 | `FetchResponse` | provider-fetch | Same + type-safe Map → `Map<String,Object>` | Low — `expiresIn` must remain String (INV-PF-04) |

### Phase 2: Utilities (Low Invariant Risk)

| Order | Class | Module | Changes | Risk |
|-------|-------|--------|---------|------|
| 2.1 | `IsoExpiryParser` | provider-fetch | Replace SimpleDateFormat → java.time.Instant.parse() | Medium — fixes INV-PF-04 bug (behavioral change!) |
| 2.2 | `PolicyXmlReader` | catalog-sync | Replace DOM → StAX or keep DOM with XXE protection; try-with-resources | Medium — must preserve namespace/attribute names (INV-X-01, INV-CS-04) |
| 2.3 | `PolicyXmlReader` | provider-fetch | Same as above | Medium — must preserve namespace/attribute names (INV-X-01, INV-PF-02) |

### Phase 3: Caches (High Invariant Risk)

| Order | Class | Module | Changes | Risk |
|-------|-------|--------|---------|------|
| 3.1 | `HandleCursorCache` | catalog-sync | Add generics, replace HashMap → ConcurrentHashMap or Caffeine, add proper locking | **High** — must preserve cascade behavior (INV-CS-04) |
| 3.2 | `IpBoundQuotaCache` | provider-fetch | Add generics, decide on Jedis (connect or remove), modernize quota tracking | **High** — must preserve rolling window semantics (INV-PF-03) |

### Phase 4: Clients (Medium Invariant Risk)

| Order | Class | Module | Changes | Risk |
|-------|-------|--------|---------|------|
| 4.1 | `SessionHandleClient` | catalog-sync | Replace HttpClient 3.1 → java.net.http; replace crude JSON → Jackson; try-with-resources | Medium — wire format must be preserved (INV-CS-01 step 1) |
| 4.2 | `CatalogSoapClient` | catalog-sync | Replace HttpClient 3.1; replace StringBuffer → StringBuilder; replace DOM response parsing → JAXB or Jackson XML; replace byte-by-byte I/O | Medium — SOAP envelope, SOAPAction, field names must match (INV-CS-01/02/03) |
| 4.3 | `LegacyFetchClient` | provider-fetch | Replace HttpClient 3.1; replace crude JSON parsing; modernize both PUT/POST shapes | Medium — both shapes and field names must be preserved (INV-PF-01) |

### Phase 5: Handlers (Orchestration)

| Order | Class | Module | Changes | Risk |
|-------|-------|--------|---------|------|
| 5.1 | `CatalogSyncPolicyHandler` | catalog-sync | Replace System.out.println → SLF4J; modernize error handling; update to use modernized components | Low (if components below are correct) |
| 5.2 | `FetchPolicyHandler` | provider-fetch | Same as above | Low (if components below are correct) |

### Phase 6: OSGi Scaffolding (Platform Decision)

| Order | Class | Module | Changes | Risk |
|-------|-------|--------|---------|------|
| 6.1 | `BundleActivator` | catalog-sync | Replace with Spring Boot auto-configuration or CDI; or modernize OSGi | **High** — requires platform decision |
| 6.2 | `BundleActivator` | provider-fetch | Same as above | **High** |
| 6.3 | `PolicyHandler` (stub) | both | Replace fictional base class with real framework contract | **High** — cross-layer change |
| 6.4 | XML descriptors | both | MANIFEST.MF, bundle-descriptor, deployment.xml — replace or remove based on platform choice | **High** — cross-layer change |
| 6.5 | WS-Policy XML | both | Migrate to Spring externalized config, or keep if remaining on Akana | Medium — INV-X-01 cross-layer |
