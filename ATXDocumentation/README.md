# Akana Legacy Connectors — Comprehensive Codebase Analysis

> **Repository**: `akana-legacy-connectors` (com.acme.demo:akana-legacy-connectors:1.0.0-SNAPSHOT)
> **Analysis Date**: 2026-04-14
> **Codebase Size**: ~2,864 lines across 2 OSGi Java bundles

---

## Table of Contents

### Root-Level Documents
| Document | Description |
|----------|-------------|
| [Project Overview](project-overview.md) | Executive summary, technology stack, module inventory |
| [Technical Debt Report](technical-debt-report.md) | **⚠️ START HERE** — AWS transformation recommendation + prioritized tech debt |

### Architecture (`architecture/`)
| Document | Description |
|----------|-------------|
| [System Overview](architecture/system-overview.md) | High-level system architecture, gateway integration model |
| [Components](architecture/components.md) | Per-connector component breakdown with class roles |
| [Dependencies](architecture/dependencies.md) | Internal and external dependency graph with versions |
| [Patterns](architecture/patterns.md) | Architectural and design patterns identified |

### Behavior (`behavior/`) — *Early Access*
| Document | Description |
|----------|-------------|
| [Business Logic](behavior/business-logic.md) | Block-level business rules per class/module |
| [Workflows](behavior/workflows.md) | Application-level workflows (catalog-sync chained flow, provider-fetch dual-shape flow) |
| [Decision Logic](behavior/decision-logic.md) | All decision points in application code |
| [Error Handling](behavior/error-handling.md) | Exception patterns, recovery strategies, fail-safe defaults |

### Technical Debt (`technical-debt/`)
| Document | Description |
|----------|-------------|
| [Summary](technical-debt/summary.md) | Overview of all technical debt findings |
| [Outdated Components](technical-debt/outdated-components.md) | Detailed analysis of obsolete components with versions |
| [Maintenance Burden](technical-debt/maintenance-burden.md) | Areas requiring significant maintenance attention |
| [Remediation Plan](technical-debt/remediation-plan.md) | Prioritized action items with specific upgrade paths |

### Reference (`reference/`)
| Document | Description |
|----------|-------------|
| [Program Structure](reference/program-structure.md) | Complete structural hierarchy — packages, classes, methods |
| [Interfaces](reference/interfaces.md) | All public APIs — PolicyHandler contract, client methods, cache APIs |
| [Data Models](reference/data-models.md) | Type definitions — SessionHandle, CatalogCursor, FetchRequest, FetchResponse |
| [API Reference](reference/api-reference.md) | External protocol contracts — REST endpoints, SOAP operations, XSD schema |

### Analysis (`analysis/`)
| Document | Description |
|----------|-------------|
| [Code Metrics](analysis/code-metrics.md) | LOC, class counts, method counts, file inventory |
| [Complexity Analysis](analysis/complexity-analysis.md) | Cyclomatic complexity, cognitive complexity indicators |
| [Dependency Analysis](analysis/dependency-analysis.md) | Internal and external dependency mapping with criticality |
| [Security Patterns](analysis/security-patterns.md) | Code-level security implementations and concerns |

### Diagrams (`diagrams/`)
| Document | Description |
|----------|-------------|
| [Structural Diagrams](diagrams/structural/) | Component, class, package, deployment diagrams |
| [Behavioral Diagrams](diagrams/behavioral/) | Sequence, activity, state diagrams |
| [Architecture Diagrams](diagrams/architecture/) | System context, integration patterns, service maps |

### Migration (`migration/`)
| Document | Description |
|----------|-------------|
| [Component Order](migration/component-order.md) | Dependency-based migration sequence |
| [Test Specifications](migration/test-specifications.md) | Test cases for invariant verification |
| [Validation Criteria](migration/validation-criteria.md) | Success criteria for modernization |

### Specialized (`specialized/`)
| Document | Description |
|----------|-------------|
| [API Documentation](specialized/api-documentation.md) | Request/response examples from WSDL/XSD/REST descriptors |
| [Legacy Modernization Targets](specialized/legacy-modernization-targets.md) | Grouped modernization targets with readiness assessment |
| [Akana Platform Footprint](specialized/akana-platform-footprint.md) | Every Akana-specific file and its role |
| [Cross-Layer Wiring](specialized/cross-layer-wiring.md) | Java↔XML runtime interaction map |
| [Business Invariants](specialized/business-invariants.md) | All 12 invariant IDs with rules and implementation locations |

---

## Quick Navigation by Topic

- **"What does this system do?"** → [Project Overview](project-overview.md), [System Overview](architecture/system-overview.md)
- **"What needs fixing first?"** → [Technical Debt Report](technical-debt-report.md)
- **"How do the two connectors work?"** → [Workflows](behavior/workflows.md), [Business Logic](behavior/business-logic.md)
- **"What are the invariants I must preserve?"** → [Business Invariants](specialized/business-invariants.md)
- **"How do Java and XML interact?"** → [Cross-Layer Wiring](specialized/cross-layer-wiring.md)
- **"What's the migration order?"** → [Component Order](migration/component-order.md)
- **"What libraries are outdated?"** → [Outdated Components](technical-debt/outdated-components.md)
- **"What are the API contracts?"** → [API Reference](reference/api-reference.md)
