# Akana Legacy Connectors — Project Brief

## Purpose

This repository contains two Akana OSGi custom connector bundles that mediate between an Akana API Gateway platform and external provider APIs. The connectors implement multi-step authentication/session flows, caching with lifecycle dependencies, IP-bound rate limiting, and dual-shape request support.

## Platform Context

- 13 Akana clusters, 2,000+ production APIs
- 17M average / 23.94M peak daily API calls
- 85% REST, 15% SOAP, payloads up to 25MB
- 32 custom Java OSGi connector bundles
- Target state: vendor-neutral modern Java REST (no API Gateway / Kong coupling)

## Connector Descriptions

### 1. Catalog Sync Connector

Implements a chained two-step REST→SOAP flow with parent-child cache cascade:

1. REST call fetches a session handle (analogous to an OAuth token)
2. SOAP `startCatalogSessionWithHandle` uses that handle to retrieve paged catalog results
3. Hand-rolled synchronized HashMap cache stores session handles (parent) and paged cursors (child)
4. When a parent session expires or is force-evicted, all child cursors are invalidated immediately

### 2. Provider Fetch Connector

Implements dual coexisting request shapes (PUT + POST) with IP-bound rolling-window rate limiting:

1. Two HTTP methods for the same logical fetch: PUT with query parameters, POST with JSON body
2. Per-IP quota: max 24 fetches per IP per 24-hour rolling window (not calendar day)
3. Response carries ISO-8601 timestamp parsed with SimpleDateFormat — known Z-handling bug preserved
4. References Jedis 2.x with JedisPool field (not connected) — shape visible for modernization

## Artifact Shape

Each connector is an OSGi bundle consisting of:

- Java source code (policy handler, clients, cache, models, utilities)
- WS-Policy XML (timeout, TTL, rate limit, fault mapping configuration)
- WSDL + XSD (SOAP service contract and schema definitions)
- REST descriptor XML (REST operation definitions)
- OSGi manifests (MANIFEST.MF, bundle-descriptor.xml, deployment.xml)
- config.properties (hardcoded endpoints and settings)

## Key Constraint

These connectors are NOT standalone Java applications. They are multi-artifact API integration contracts where Java code, XML configuration, XSD schemas, WSDL definitions, and REST descriptors all form an interconnected contract with external provider APIs. Modernization must preserve these cross-artifact contracts.
