# Technical Debt Report — Akana Legacy Connectors

> **Back to**: [README](README.md) · **Details**: [Summary](technical-debt/summary.md) · [Outdated Components](technical-debt/outdated-components.md) · [Maintenance Burden](technical-debt/maintenance-burden.md) · [Remediation Plan](technical-debt/remediation-plan.md)

---

## 🎯 AWS Transformation Recommendation

### **RECOMMENDED TRANSFORMATIONS: AWS/java-version-upgrade**

This codebase targets Java 8 (source/target 1.8 in Maven) with extensive use of pre-Java-8 idioms (raw types, StringBuffer, SimpleDateFormat, Date/Calendar, verbose try/catch/finally). The `AWS/java-version-upgrade` transformation can modernize the Java version to a supported LTS release (e.g., Java 17 or 21), updating language features, compiler settings, and migrating `javax.*` imports to `jakarta.*` where applicable. This addresses the highest-severity technical debt item (EOL Java 8 runtime) and enables subsequent modernization of dependent libraries.

---

## Executive Summary

The `akana-legacy-connectors` repository carries **significant technical debt** concentrated in three areas: an EOL language runtime (Java 8), multiple EOL/deprecated libraries, and legacy code patterns throughout. The codebase is small (~2,864 LOC) which makes remediation feasible, but the tight coupling between Java business logic and XML scaffolding means modernization must be carefully sequenced to preserve 12 documented business invariants.

---

## Prioritized Findings

### 🔴 High Severity — EOL/Deprecated Runtimes and Frameworks

| # | Finding | Current | Recommended | Impact |
|---|---------|---------|-------------|--------|
| 1 | **Java 8 runtime** | 1.8 (source/target) | Java 17 or 21 LTS | EOL for Oracle commercial use; limited community support; blocks adoption of modern language features and libraries |
| 2 | **Apache HttpClient 3.1** | 3.1 | Apache HttpClient 5.x or Java 11+ HttpClient | **EOL since 2007** — no security patches; critical runtime dependency for all outbound HTTP calls |
| 3 | **javax.xml.ws (JAX-WS) 2.3.1** | 2.3.1 | jakarta.xml.ws 4.0+ | Deprecated `javax.*` namespace removed in Jakarta EE 9+; incompatible with modern application servers |

### 🟡 Medium Severity — Outdated Runtime Dependencies

| # | Finding | Current | Recommended | Impact |
|---|---------|---------|-------------|--------|
| 4 | **Jedis 2.9.0** | 2.9.0 | Jedis 5.x or Lettuce | Outdated; missing performance improvements and security fixes; currently imported but not connected |
| 5 | **Commons Logging 1.2** | 1.2 | SLF4J 2.x + Logback | Outdated bridge; no structured logging support; prefer SLF4J for modern logging |
| 6 | **OSGi Core 6.0.0** | 6.0.0 | OSGi Core 8.0+ or migrate away from OSGi | Outdated specification version; entire OSGi container model may be replaced |

### 🟢 Low Severity — Dev/Build Tooling and Code Quality

| # | Finding | Current | Recommended | Impact |
|---|---------|---------|-------------|--------|
| 7 | **maven-compiler-plugin 3.8.1** | 3.8.1 | 3.13+ | Outdated build plugin; missing Java 17+ compilation support |
| 8 | **Zero test coverage** | None | JUnit 5 + Mockito | No tests exist anywhere in the codebase |
| 9 | **System.out.println logging** | 50+ occurrences | SLF4J structured logging | No log levels, no timestamps, potential data leakage |
| 10 | **Raw types / StringBuffer / SimpleDateFormat** | Throughout codebase | Generics, StringBuilder, java.time | Java 8 idioms that reduce type safety and performance |

---

## Navigation to Detailed Analysis

- **[Summary](technical-debt/summary.md)** — Overview of all debt categories
- **[Outdated Components](technical-debt/outdated-components.md)** — Every outdated dependency with version details
- **[Maintenance Burden](technical-debt/maintenance-burden.md)** — Patterns requiring ongoing maintenance effort
- **[Remediation Plan](technical-debt/remediation-plan.md)** — Prioritized action items with specific upgrade paths
- **[Analysis: Tech Debt](analysis/tech-debt.md)** — Code-level debt assessment with file/line references
- **[Legacy Modernization Targets](specialized/legacy-modernization-targets.md)** — Grouped modernization readiness assessment
