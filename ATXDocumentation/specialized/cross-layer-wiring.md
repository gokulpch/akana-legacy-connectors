# Cross-Layer Wiring — Java ↔ XML Runtime Interaction Map

> **Back to**: [README](../README.md) · **Related**: [Business Invariants](business-invariants.md) · [Patterns](../architecture/patterns.md) · [Workflows](../behavior/workflows.md)

---

## WS-Policy XML → Java Method Mapping

### catalog-sync-connector (`catalog-sync.xml` → `PolicyXmlReader`)

| XML Element | Attribute | Value | Java Method | File | Line |
|-------------|-----------|-------|-------------|------|------|
| `lg:timeout` | `millis` | `30000` | `PolicyXmlReader.readTimeoutMillis()` | `catalog/util/PolicyXmlReader.java` | ~66 |
| `lg:cacheTtl` | `parentSeconds` | `3600` | `PolicyXmlReader.readParentTtlSeconds()` | `catalog/util/PolicyXmlReader.java` | ~86 |
| `lg:cacheTtl` | `childSeconds` | `900` | `PolicyXmlReader.readChildTtlSeconds()` | `catalog/util/PolicyXmlReader.java` | ~106 |
| `lg:faultMapping/lg:rule` | `providerCode="0"`, `outcome="success"` | — | **NOT READ** — hardcoded in `CatalogResponse.isSuccess()` | `catalog/model/CatalogResponse.java` | ~82 |
| `lg:endpoints/lg:handleEndpoint` | text content | `${catalog.handle.endpoint}` | **NOT READ** — endpoint loaded from `config.properties` | `catalog/client/SessionHandleClient.java` | ~36 |
| `lg:endpoints/lg:soapEndpoint` | text content | `${catalog.soap.endpoint}` | **NOT READ** — endpoint loaded from `config.properties` | `catalog/client/CatalogSoapClient.java` | ~42 |
| `lg:retry` | `maxAttempts="3"`, `backoffMillis="500"` | — | **NOT READ** — no retry logic implemented in Java | — | — |

### provider-fetch-connector (`provider-fetch.xml` → `PolicyXmlReader`)

| XML Element | Attribute | Value | Java Method | File | Line |
|-------------|-----------|-------|-------------|------|------|
| `lg:timeout` | `millis` | `30000` | `PolicyXmlReader.readTimeoutMillis()` | `fetch/util/PolicyXmlReader.java` | ~66 |
| `lg:rateLimit` | `perIpPer24h` | `24` | `PolicyXmlReader.readRateLimitPerIp()` | `fetch/util/PolicyXmlReader.java` | ~86 |
| `lg:faultMapping/lg:rule` | `providerCode="0"`, `outcome="success"` | — | **NOT READ** — quota failure mapped to exception in Java | `fetch/FetchPolicyHandler.java` | ~93 |
| `lg:endpoints/lg:fetchEndpoint` | text content | `${fetch.provider.endpoint}` | **NOT READ** — endpoint loaded from `config.properties` | `fetch/LegacyFetchClient.java` | ~33 |
| `lg:retry` | `maxAttempts="3"`, `backoffMillis="500"` | — | **NOT READ** — no retry logic implemented in Java | — | — |

---

## OSGi Service Registration Chain

### catalog-sync-connector

```
MANIFEST.MF
  Bundle-Activator: com.acme.demo.catalog.BundleActivator
  Import-Package: javax.xml.namespace, javax.xml.parsers, javax.xml.soap,
                  javax.xml.ws, javax.xml.ws.handler, javax.xml.ws.soap,
                  org.osgi.framework, org.apache.commons.httpclient,
                  org.apache.commons.httpclient.methods,
                  org.apache.commons.logging, org.w3c.dom, org.xml.sax
  Export-Package: com.acme.demo.catalog
       │
       ▼
BundleActivator.start(BundleContext)
  → new CatalogSyncPolicyHandler()
  → policyHandler.init()
       │
       ▼
bundle-descriptor.xml
  <service>
    <interface>com.akana.policy.PolicyHandler</interface>
    <implementation>com.acme.demo.catalog.CatalogSyncHandler</implementation>
    <property policy.name="CatalogSync" policy.version="1.0"/>
  </service>
       │
       ▼
deployment.xml
  <policy-attachment>
    <policy-file>akana/policy/catalog-sync.xml</policy-file>
    <applies-to>
      {http://acme.example.com/akana/service/catalog}CatalogService
    </applies-to>
  </policy-attachment>
```

### provider-fetch-connector

```
MANIFEST.MF
  Bundle-Activator: com.acme.demo.fetch.BundleActivator
  Import-Package: javax.xml.parsers, org.osgi.framework,
                  org.apache.commons.httpclient,
                  org.apache.commons.httpclient.methods,
                  org.apache.commons.logging, org.w3c.dom, org.xml.sax,
                  redis.clients.jedis
  Export-Package: com.acme.demo.fetch
       │
       ▼
BundleActivator.start(BundleContext)
  → new FetchPolicyHandler()
  → policyHandler.init()
       │
       ▼
bundle-descriptor.xml
  <service>
    <interface>com.akana.policy.PolicyHandler</interface>
    <implementation>com.acme.demo.fetch.FetchPolicyHandler</implementation>
    <property policy.name="ProviderFetch" policy.version="1.0"/>
  </service>
       │
       ▼
deployment.xml
  <policy-attachment>
    <policy-file>akana/policy/provider-fetch.xml</policy-file>
    <applies-to>
      <service-name>ProviderFetchService</service-name>
    </applies-to>
  </policy-attachment>
```

---

## config.properties → Java Mapping

### catalog-sync-connector

| Property Key | Value | Read By | Method |
|-------------|-------|---------|--------|
| `catalog.handle.endpoint` | `http://provider.example.acme/.../session-handle/issue` | `SessionHandleClient` | `loadConfiguration()` |
| `catalog.soap.endpoint` | `http://provider.example.acme/catalog/soap` | `CatalogSoapClient` | `loadConfiguration()` |
| `catalog.client.id` | `catalogsync` | `SessionHandleClient` | `loadConfiguration()` |
| `catalog.grant.type` | `session` | `SessionHandleClient` | `loadConfiguration()` |

### provider-fetch-connector

| Property Key | Value | Read By | Method |
|-------------|-------|---------|--------|
| `fetch.provider.endpoint` | `http://provider.example.acme/data/v1/fetch` | `LegacyFetchClient` | `loadConfiguration()` |
| `fetch.preferred.verb` | `PUT` | `FetchPolicyHandler` | `loadPreferredVerb()` |
| `fetch.redis.host` | `localhost` | — | **NOT READ** — Jedis not connected |
| `fetch.redis.port` | `6379` | — | **NOT READ** |
| `fetch.redis.timeout.millis` | `2000` | — | **NOT READ** |

---

## Cross-Layer Gaps

| Gap | XML Declaration | Java Implementation | Impact |
|-----|----------------|--------------------|---------| 
| **Retry not implemented** | `lg:retry maxAttempts="3" backoffMillis="500"` in both policy files | No Java code reads or implements retry | Transient failures are not retried |
| **Endpoint placeholders unused** | `lg:endpoints` elements in both policy files | Endpoints loaded from `config.properties`, not XML | Dual-source configuration — risk of drift |
| **Fault mapping hardcoded** | `lg:faultMapping` rules in both policy files | `responseCode == 0` hardcoded in `CatalogResponse.isSuccess()` | XML rules are documentation-only |
