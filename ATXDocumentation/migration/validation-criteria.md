# Validation Criteria — Success Criteria for Modernization

> **Back to**: [README](../README.md) · **Related**: [Test Specifications](test-specifications.md) · [Component Order](component-order.md) · [Business Invariants](../specialized/business-invariants.md)

---

## Mandatory Criteria (All Must Pass)

### 1. All 12 Invariants Preserved
Every invariant must be verified by its corresponding test (see [Test Specifications](test-specifications.md)):

| Invariant | Description | Verification Method |
|-----------|-------------|-------------------|
| INV-X-01 | Policy config read from XML via DOM | T-X-01: Values match XML |
| INV-X-02 | Fault mapping consistency | T-X-02: responseCode==0 → success |
| INV-CS-01 | Two-step chained call | T-CS-01: Handle passed verbatim REST→SOAP |
| INV-CS-02 | responseCode field name + success==0 | T-CS-02: Exact name, exact condition |
| INV-CS-03 | Required field names | T-CS-03: handle, locale, newAlert exact |
| INV-CS-04 | Parent-child cache cascade | T-CS-04: Parent expiry invalidates children |
| INV-CS-05 | Hand-rolled cache (or modern equivalent) | T-CS-05: Concurrent correctness |
| INV-PF-01 | Dual request shapes | T-PF-01: PUT query + POST JSON both work |
| INV-PF-02 | Per-IP rate limit | T-PF-02: Max N enforced |
| INV-PF-03 | Rolling window | T-PF-03: Not calendar day |
| INV-PF-04 | ISO-8601 handling | T-PF-04: Z-suffix parsed correctly |
| INV-PF-05 | Jedis reference | T-PF-05: Connected or cleanly removed |

### 2. Protocol Surfaces Unchanged

| Surface | Verification |
|---------|-------------|
| catalog-sync REST request | POST form-urlencoded with `grant_type` + `client_id` |
| catalog-sync SOAP request | XML envelope with exact namespace, SOAPAction header |
| catalog-sync SOAP response parsing | `responseCode`, `handle`, `locale`, `newAlert`, `cursor`, `catalogItem` extracted by name |
| provider-fetch PUT request | Query params: `account`, `region`, `brandID` (exact casing) |
| provider-fetch POST request | JSON body: `account`, `region`, `brandID` (exact keys) |
| provider-fetch response parsing | `cacheKey`, `expiresIn`, `data` extracted by name |

### 3. Wire-Level Compatibility
- Gateway callers must not see any change in request/response format
- External provider requests must remain byte-identical (same headers, same body format, same field names)
- HTTP methods (POST, PUT) must remain the same
- Content-Type headers must remain the same

### 4. Test Coverage
- All 12 invariants have at least one test case
- All tests pass on the modernized codebase
- No regressions in business logic

---

## Recommended Criteria (Should Pass)

### 5. Build Modernization
- [ ] Java 17+ compilation succeeds with no warnings
- [ ] `maven-compiler-plugin` updated to 3.13+
- [ ] `<release>17</release>` replaces `<source>`/`<target>`
- [ ] All deprecated API usage eliminated (no `new Long()`, no `StringBuffer`, no `SimpleDateFormat`)

### 6. Dependency Modernization
- [ ] Apache HttpClient 3.1 fully replaced (zero imports from `org.apache.commons.httpclient`)
- [ ] commons-logging replaced by SLF4J (zero imports from `org.apache.commons.logging`)
- [ ] javax.xml.ws removed or migrated to jakarta.xml.ws
- [ ] Jedis 2.9.0 either upgraded to 5.x and connected, or completely removed
- [ ] All `System.out.println` replaced with structured logging

### 7. Code Quality
- [ ] Zero raw types (all collections parameterized)
- [ ] Zero `StringBuffer` (all replaced with `StringBuilder`)
- [ ] Zero `SimpleDateFormat` (replaced with `java.time`)
- [ ] Try-with-resources used for all stream/connection management
- [ ] XXE protection enabled on all `DocumentBuilderFactory` instances
- [ ] No hardcoded credentials in source code

### 8. Cross-Layer Alignment
- [ ] All WS-Policy XML elements are either read by Java or removed
- [ ] No configuration drift between XML, properties, and Java defaults
- [ ] Retry logic implemented (reads `lg:retry` from XML) or `lg:retry` removed

---

## Acceptance Checklist

```
□ All 12 invariant tests pass
□ Wire-level compatibility verified (request/response unchanged)
□ No EOL dependencies remain (HttpClient 3.1, javax.xml.ws)
□ Java 17+ compilation succeeds
□ Structured logging in place (no System.out.println)
□ Test coverage > 0% (all invariants covered)
□ Security: XXE protection, no hardcoded credentials
□ Documentation updated to reflect changes
```
