# Legacy Modernization Targets — Grouped Assessment

> **Back to**: [README](../README.md) · **Related**: [Remediation Plan](../technical-debt/remediation-plan.md) · [Component Order](../migration/component-order.md) · [Business Invariants](business-invariants.md)

---

## Category 1: LANGUAGE (Java 8 Idioms)

| Target | Locations | Safe to Modernize? | Invariant Risk |
|--------|-----------|--------------------|----|
| Raw types (`HashMap` without generics) | HandleCursorCache, IpBoundQuotaCache, CatalogResponse, FetchResponse | ✅ **Yes** — pure refactoring | None |
| `StringBuffer` → `StringBuilder` | All model toString(), SOAP/JSON body construction, URL building | ✅ **Yes** — drop-in replacement | None |
| Manual null checks → `Optional` | All cache/client/handler classes | ✅ **Yes** — refactoring only | None |
| `SimpleDateFormat` → `java.time` | IsoExpiryParser | ⚠️ **Yes, but changes behavior** | INV-PF-04: fixes Z-handling bug — cached responses will stop being always treated as expired |
| Verbose try/catch/finally → try-with-resources | All client/reader classes (~12 blocks) | ✅ **Yes** — equivalent semantics | None |
| `Date`/`Calendar` → `java.time` | IsoExpiryParser | ✅ **Yes** — same behavior if parsed correctly | INV-PF-04 (see above) |
| `new Long(x)` / `new Byte(x)` → valueOf | IpBoundQuotaCache, CatalogSoapClient | ✅ **Yes** — identical behavior | None |

---

## Category 2: LIBRARIES

| Target | Current → Replacement | Safe to Modernize? | Invariant Risk |
|--------|----------------------|--------------------|----|
| Apache HttpClient 3.1 → java.net.http or HC5 | `commons-httpclient:3.1` → JDK built-in or `httpclient5` | ⚠️ **Requires care** — wire format must be preserved | INV-CS-01 (request format), INV-PF-01 (dual shapes) |
| commons-logging → SLF4J | `commons-logging:1.2` → `slf4j-api:2.x` + Logback | ✅ **Yes** — log statements only | None |
| javax.xml.ws → remove or jakarta | `jaxws-api:2.3.1` | ✅ **Yes** — not used in Java code, only MANIFEST.MF | None |
| DOM → StAX or JAXB | `javax.xml.parsers` / `org.w3c.dom` | ⚠️ **Requires care** — namespace/attribute names must match | INV-X-01 (cross-layer), INV-CS-02/03 (field names) |
| Jedis 2.x → Jedis 5.x or remove | `jedis:2.9.0` | ✅ **Yes** — dead code currently | INV-PF-05 (if connecting for real) |

---

## Category 3: PATTERNS

| Target | Locations | Safe to Modernize? | Invariant Risk |
|--------|-----------|--------------------|----|
| Hardcoded endpoints → externalized config | Both config.properties | ✅ **Yes** — deployment configuration | None |
| Hand-rolled synchronized caches → Caffeine/Redis | HandleCursorCache, IpBoundQuotaCache | ⚠️ **High risk** — behavior must be preserved | INV-CS-04 (cascade), INV-PF-03 (rolling window) |
| Thread.sleep retry (declared in XML, not implemented) | lg:retry in both policy XMLs | ✅ **Yes** — additive, no existing behavior to break | None |
| System.out.println → SLF4J | ~67 occurrences across all classes | ✅ **Yes** — logging only | None |
| Zero tests → add test suite | No src/test/ anywhere | ✅ **Yes** — additive | None |
| Crude indexOf JSON parsing → Jackson | SessionHandleClient, LegacyFetchClient | ⚠️ **Requires care** — field names must match exactly | INV-CS-01 (handle, expires_in), INV-PF-04 (cacheKey, expiresIn) |

---

## Category 4: AKANA SCAFFOLDING

| Target | Locations | Safe to Modernize? | Invariant Risk |
|--------|-----------|--------------------|----|
| BundleActivator → Spring Boot / CDI | Both BundleActivator classes | ❌ **Platform decision required** | Cross-layer: MANIFEST.MF, bundle-descriptor, deployment.xml all change |
| PolicyHandler base class → framework contract | Both PolicyHandler stubs | ❌ **Platform decision required** | All handler behavior references this contract |
| bundle-descriptor → Spring beans / CDI producers | Both bundle-descriptor.xml | ❌ **Platform decision required** | OSGi service registration chain |
| WS-Policy XML → Spring externalized config | Both policy XML files | ⚠️ **Cross-layer change** | INV-X-01: Java PolicyXmlReader must change to read from new source |

---

## Modernization Readiness Summary

### Straightforward (Low Risk)
- Replace `StringBuffer` → `StringBuilder`
- Add generics to raw types
- Replace `new Long()` / `new Byte()` → `valueOf()`
- Replace commons-logging → SLF4J
- Replace System.out.println → structured logging
- Remove unused jaxws-api dependency
- Add try-with-resources
- Add test suite

### Requires Invariant Preservation (Medium Risk)
- Replace HttpClient 3.1 → must preserve exact request wire format
- Replace DOM parsing → must preserve namespace/element/attribute names
- Replace crude JSON parsing → must preserve exact field name extraction
- Fix ISO-8601 bug → changes caching behavior (currently always expires)

### Requires Platform Decision (High Risk)
- Replace OSGi container model (BundleActivator, MANIFEST.MF, bundle-descriptor)
- Replace PolicyHandler contract
- Replace WS-Policy XML configuration source
- These are cross-layer changes requiring coordination between Java and XML

### Business Rules Safe to Move Across API Replacements
- Response success condition (`responseCode == 0`)
- Cache TTL values (numeric, easily configurable)
- Rate limit values (numeric, easily configurable)
- Timeout values (numeric, easily configurable)

### Business Rules Crossing Java/XML Boundary
- **Timeout**: value in XML, read by Java PolicyXmlReader, applied nowhere (config loaded but `timeoutMillis` field is set and never used in HTTP client config)
- **Cache TTL**: values in XML, read by Java, applied to cache entries
- **Rate Limit**: value in XML, read by Java, applied in quota check
- **Fault Mapping**: declared in XML, hardcoded in Java — dual-source
- **Endpoints**: declared in XML (as placeholders), loaded from properties by Java — dual-source
- **Retry**: declared in XML, not implemented in Java — gap
