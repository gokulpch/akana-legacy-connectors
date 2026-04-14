# Technical Debt Summary

> **Back to**: [README](../README.md) · [Technical Debt Report](../technical-debt-report.md) · **Related**: [Outdated Components](outdated-components.md) · [Maintenance Burden](maintenance-burden.md) · [Remediation Plan](remediation-plan.md)

---

## Debt Categories

### 1. LANGUAGE Debt (Java 8)
- Java 8 source/target (1.8) — EOL for Oracle commercial
- Raw types (`HashMap` without generics) in cache classes
- `StringBuffer` instead of `StringBuilder` in all toString() methods and string construction
- Manual null checks throughout (no `Optional`)
- `SimpleDateFormat` (not thread-safe by design) in `IsoExpiryParser`
- Verbose try/catch/finally blocks (no try-with-resources)
- `Date` + manual millisecond arithmetic (no `java.time`)
- `new Long(now)` constructor (deprecated since Java 9)
- `new Byte(buffer[i])` constructor (deprecated since Java 9)

### 2. LIBRARY Debt
- **Apache HttpClient 3.1** — EOL since 2007, replaced by HttpComponents 4.x/5.x
- **commons-logging 1.2** — outdated, superseded by SLF4J
- **javax.xml.ws 2.3.1** — deprecated `javax.*` namespace
- **Jedis 2.9.0** — outdated (current 5.x), imported but not connected
- **DOM (org.w3c.dom)** — verbose, error-prone XML handling
- **OSGi Core 6.0.0** — outdated specification version
- **maven-compiler-plugin 3.8.1** — outdated build plugin

### 3. PATTERN Debt
- Hardcoded endpoints in `config.properties` (no environment-specific configuration)
- Hand-rolled synchronized caches (`HandleCursorCache`, `IpBoundQuotaCache`)
- Retry declared in XML (`lg:retry`) but not implemented in Java
- `System.out.println` for all logging (50+ occurrences, no log levels)
- Zero test coverage (no test directories, no test dependencies)
- Crude `indexOf`-based JSON parsing (fragile, no error recovery)
- Manual stream/connection cleanup in finally blocks
- Duplicated `PolicyHandler` stub class across modules

### 4. AKANA SCAFFOLDING Debt
- `BundleActivator` stub with System.out.println lifecycle logging
- Fictional `PolicyHandler` base class (not real Akana SDK)
- `bundle-descriptor.xml` OSGi service registration
- WS-Policy XML runtime configuration via DOM

---

## Severity Distribution

| Severity | Count | Examples |
|----------|-------|---------|
| **High** | 3 | Java 8 runtime, Apache HttpClient 3.1, javax.xml.ws 2.3.1 |
| **Medium** | 3 | Jedis 2.9.0, commons-logging 1.2, OSGi Core 6.0.0 |
| **Low** | 4+ | maven-compiler-plugin, zero tests, System.out.println, raw types |

---

## Impact Assessment

| Category | Risk | Scope |
|----------|------|-------|
| **Security** | High — EOL libraries receive no security patches | All outbound HTTP communication |
| **Maintainability** | High — no tests, no structured logging, verbose patterns | Entire codebase |
| **Performance** | Low — small codebase, but StringBuffer and byte-by-byte I/O are wasteful | Client classes, model toString() |
| **Compatibility** | High — javax.* namespace incompatible with Jakarta EE 9+ | catalog-sync connector |
