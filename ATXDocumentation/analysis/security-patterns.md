# Security Patterns

> **Back to**: [README](../README.md) · **Related**: [Error Handling](../behavior/error-handling.md) · [Technical Debt Report](../technical-debt-report.md)

---

## Summary

This is a **synthetic demo asset** (NOT FOR PRODUCTION) with **no security controls implemented**. The findings below represent security concerns that would need to be addressed before any production deployment.

---

## Findings

### 1. Hardcoded Credentials in config.properties
- **Severity**: High
- **Location**: `catalog-sync-connector/src/main/resources/config.properties`
  ```properties
  catalog.client.id=catalogsync
  catalog.grant.type=session
  ```
- **Risk**: Client credentials stored in plain text in source-controlled file
- **Remediation**: Use environment variables, vault integration, or encrypted configuration

### 2. No TLS/SSL Configuration
- **Severity**: High
- **Locations**: All client classes — `SessionHandleClient`, `CatalogSoapClient`, `LegacyFetchClient`
- **Evidence**: All endpoints use `http://` (not `https://`); no SSL context configuration on `HttpClient`
- **Risk**: Credentials and data transmitted in plain text
- **Remediation**: Configure HTTPS endpoints; set up SSL context with certificate validation

### 3. System.out.println Data Leakage
- **Severity**: Medium
- **Locations**: All classes (~50+ occurrences)
- **Examples**:
  - `"[AUDIT] Session handle fetched: " + handle` — logs opaque handle value
  - `"[AUDIT] ERROR in handleRequest: " + e.getMessage()` — logs exception details
  - `"[CatalogSoapClient] Loaded SOAP endpoint: " + soapEndpoint` — logs internal URL
  - `"[IsoExpiryParser] ERROR parsing timestamp: " + isoTimestamp` — logs raw data
- **Risk**: Sensitive data written to stdout may be captured by log aggregators, container logs, or process monitors
- **Remediation**: Use structured logging with sensitive field redaction

### 4. No Input Validation
- **Severity**: Medium
- **Locations**: All `handleRequest()` methods, all client methods
- **Evidence**: No validation of input parameters; mock values hardcoded (`"192.168.1.100"`, `"ACCT001"`, `"US-EAST"`, `"BRAND-X"`)
- **Risk**: In production, unvalidated input could lead to injection attacks (URL injection in query params, XML injection in SOAP envelope)
- **Remediation**: Validate and sanitize all request parameters; use parameterized URL construction

### 5. XML External Entity (XXE) Risk
- **Severity**: Medium
- **Locations**: Both `PolicyXmlReader` classes, `CatalogSoapClient.parseSoapResponse()`
- **Evidence**: `DocumentBuilderFactory.newInstance()` used without disabling external entities:
  ```java
  DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
  factory.setNamespaceAware(true);
  // No XXE protection:
  // factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
  ```
- **Risk**: If malicious XML is received from external provider, XXE could allow file disclosure or SSRF
- **Remediation**: Disable DTD and external entities in DocumentBuilderFactory

### 6. Exception Message Leakage
- **Severity**: Low
- **Locations**: All catch blocks
- **Evidence**: Full exception messages (including stack traces via `e.printStackTrace()`) are logged and potentially exposed
- **Risk**: Internal architecture details (class names, method names, URLs) visible in error output
- **Remediation**: Log detailed errors server-side; return generic error messages to callers

### 7. SimpleDateFormat Thread Safety
- **Severity**: Low
- **Location**: `IsoExpiryParser.parseExpiryTimestamp()`
- **Evidence**: Creates new `SimpleDateFormat` per call (mitigating), but the choice of `SimpleDateFormat` is itself a concern
- **Risk**: If refactored to a shared instance (common mistake), thread-safety issues arise
- **Remediation**: Replace with `java.time.DateTimeFormatter` (thread-safe by design)

### 8. No Authentication/Authorization Patterns
- **Severity**: Informational (synthetic demo)
- **Evidence**: No auth checks in `handleRequest()` methods; no token validation; no role-based access
- **Remediation**: In production, the Akana gateway would handle authentication. Handler-level authorization may be needed.

---

## Security Posture Summary

| Area | Status | Notes |
|------|--------|-------|
| Authentication | ❌ Not implemented | Expected to be handled by gateway |
| Authorization | ❌ Not implemented | No role checks in handlers |
| Transport Security | ❌ HTTP only | No TLS configuration |
| Credential Management | ❌ Hardcoded | Plain text in config.properties |
| Input Validation | ❌ Not implemented | Mock values only |
| XML Security (XXE) | ❌ Not protected | DocumentBuilderFactory defaults |
| Logging Security | ❌ Leaks sensitive data | System.out.println with raw values |
| Error Handling | ⚠️ Partial | Exceptions logged but may leak internals |
