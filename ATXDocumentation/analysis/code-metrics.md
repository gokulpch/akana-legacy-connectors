# Code Metrics

> **Back to**: [README](../README.md) · **Related**: [Complexity Analysis](complexity-analysis.md) · [Dependency Analysis](dependency-analysis.md) · [Project Overview](../project-overview.md)

---

## Lines of Code Summary

| Module | Java LOC | XML/Resource LOC | Total LOC |
|--------|----------|-------------------|-----------|
| Parent POM | — | 81 | 81 |
| catalog-sync-connector | 1,260 | 321 | 1,581 |
| provider-fetch-connector | 921 | 281 | 1,202 |
| **Total** | **2,181** | **683** | **2,864** |

---

## Class Count

| Module | Java Classes | XML/Resource Files | Total Files |
|--------|-------------|-------------------|-------------|
| catalog-sync-connector | 10 | 8 | 18 |
| provider-fetch-connector | 9 | 7 | 16 |
| Parent | 0 | 1 | 1 |
| **Total** | **19** | **16** | **35** |

---

## Method Count by Class

### catalog-sync-connector

| Class | Public Methods | Private Methods | Total |
|-------|---------------|-----------------|-------|
| BundleActivator | 2 | 0 | 2 |
| CatalogSyncPolicyHandler | 3 | 0 | 3 |
| HandleCursorCache | 6 | 1 | 7 |
| CatalogSoapClient | 1 | 4 | 5 |
| SessionHandleClient | 1 | 1 | 2 |
| CatalogCursor | 12 (getters/setters) | 0 | 12 |
| CatalogResponse | 14 (getters/setters) | 0 | 14 |
| SessionHandle | 8 (getters/setters) | 0 | 8 |
| PolicyXmlReader | 3 | 1 | 4 |
| PolicyHandler (stub) | 3 | 0 | 3 |
| **Subtotal** | **53** | **7** | **60** |

### provider-fetch-connector

| Class | Public Methods | Private Methods | Total |
|-------|---------------|-----------------|-------|
| BundleActivator | 2 | 0 | 2 |
| FetchPolicyHandler | 3 | 1 | 4 |
| IpBoundQuotaCache | 4 | 0 | 4 |
| IsoExpiryParser | 2 | 0 | 2 |
| LegacyFetchClient | 2 | 2 | 4 |
| FetchRequest | 8 (getters/setters) | 0 | 8 |
| FetchResponse | 8 (getters/setters) | 0 | 8 |
| PolicyXmlReader | 2 | 1 | 3 |
| PolicyHandler (stub) | 3 | 0 | 3 |
| **Subtotal** | **34** | **4** | **38** |

### Grand Total: 87 public + 11 private = **98 methods**

---

## File Count by Type

| Extension | Count | Description |
|-----------|-------|-------------|
| `.java` | 19 | Java source files |
| `.xml` | 9 | POM files, Akana descriptors, WS-Policy, REST descriptor |
| `.xsd` | 1 | XML Schema (catalog-sync) |
| `.wsdl` | 1 | WSDL contract (catalog-sync) |
| `.properties` | 2 | Configuration files |
| `.MF` | 2 | OSGi manifests |
| `.md` | 3 | README files |
| `.yaml` | 1 | ATX config |
| **Total** | **38** | |

---

## LOC by Class

### catalog-sync-connector (top 5 by LOC)

| Rank | Class | LOC | % of Module |
|------|-------|-----|-------------|
| 1 | CatalogSoapClient | 231 | 18.3% |
| 2 | HandleCursorCache | 172 | 13.7% |
| 3 | SessionHandleClient | 160 | 12.7% |
| 4 | CatalogSyncPolicyHandler | 152 | 12.1% |
| 5 | PolicyXmlReader | 137 | 10.9% |

### provider-fetch-connector (top 5 by LOC)

| Rank | Class | LOC | % of Module |
|------|-------|-----|-------------|
| 1 | LegacyFetchClient | 211 | 22.9% |
| 2 | FetchPolicyHandler | 160 | 17.4% |
| 3 | IpBoundQuotaCache | 151 | 16.4% |
| 4 | PolicyXmlReader | 112 | 12.2% |
| 5 | IsoExpiryParser | 67 | 7.3% |

---

## Test Metrics

| Metric | Value |
|--------|-------|
| Test directories | 0 |
| Test classes | 0 |
| Test methods | 0 |
| Test coverage | **0%** |
| Test dependencies (JUnit, Mockito, etc.) | None |
