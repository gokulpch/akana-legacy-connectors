# Customer Provider Integration Specifications

This document contains the customer's original provider integration requirements that the Akana connectors implement. These specifications define the external API contracts that MUST be preserved during modernization.

---

## Example 1: Multi-Step Authentication and Session Handle Flow

### Overview

A provider integration requires a multi-step authentication and access flow:

1. The consumer obtains a provider authentication token through a REST-based SSO API (validity: 24 hours)
2. This token is used to request a session handle via a SOAP API (handle validity: 1 hour)
3. The session handle is used to invoke the actual business SOAP APIs

Both the authentication token and the session handle are cached and reused until their respective expiration times.

### Critical Constraint: Cascade Invalidation

If the primary authentication token expires, any active handles generated using that token MUST also be treated as expired, even if their individual validity period has not elapsed.

To support this complex lifecycle and dependency management, Akana has implemented a custom Java solution using Akana bundles.

### Step 1: Generate Token (REST)

Request:
```
curl --data "grant_type=password&client_id=apiaccess&username=[email]&password=[password]&client_secret=[secret]" \
  http://[appserver].[provider].com:8080/auth/realms/PKADMINJ/protocol/openid-connect/token
```

Response:
```json
{
  "access_token": "eyJhbGciOiJSUzI1NiIsInR......-C06AgxJ-eHgStIt0g",
  "expires_in": 3600,
  "refresh_expires_in": 1800,
  "refresh_token": "eyJhbGciOiJIUzI1NiIsI….08E",
  "token_type": "bearer",
  "not-before-policy": 0,
  "session_state": "88db01aa-7257-49ff-8849-f8e0892e059c",
  "scope": "profile email"
}
```

### Step 2: Get Handle (SOAP)

Request:
```xml
<soapenv:Envelope xmlns:soapenv="http://schemas.xmlsoap.org/soap/envelope/"
                  xmlns:api="http://api.provider.com/">
   <soapenv:Header/>
   <soapenv:Body>
      <api:startSessionWithToken>
         <token>eyJhbGciOiJSUzI1NiIsInR5cCIg......</token>
         <startSessionPreferredLanguages>en_GB</startSessionPreferredLanguages>
         <securitySetting>0</securitySetting>
      </api:startSessionWithToken>
   </soapenv:Body>
</soapenv:Envelope>
```

Partial Response:
```xml
<soap:Envelope xmlns:soap="http://schemas.xmlsoap.org/soap/envelope/">
   <soap:Body>
      <ns2:startSessionWithTokenResponse xmlns:ns2="http://api.provider.com/">
         <return>
            <handle>ZXlKaGJHY2lPaUpFU…..BRMllodzJpZw==</handle>
            <locale>en-gb</locale>
            <newAlert>false</newAlert>
            <responseCode>0</responseCode>
            ....
```

Response code of 0 represents success.

### Mapping to Codebase

| Customer Spec | Codebase Implementation | Notes |
|---------------|------------------------|-------|
| REST token endpoint (`/auth/realms/PKADMINJ/protocol/openid-connect/token`) | `SessionHandleClient.fetchHandle()` endpoint: `/catalog/realms/CATALOGJ/protocol/session-handle/issue` | Same URL structure, domain verbs re-skinned |
| `grant_type=password&client_id=apiaccess` | `grant_type=session&client_id=catalogsync` | Simplified (no real credentials) |
| `access_token` in response | `handle` in response | Field name re-skinned from auth to catalog domain |
| SOAP `startSessionWithToken` | SOAP `StartCatalogSessionRequest` | Operation name re-skinned |
| `<token>` in SOAP body | `<tns:handle>` in SOAP body | Element name re-skinned |
| Response fields: `handle`, `locale`, `newAlert`, `responseCode` | Identical field names in `CatalogResponse` and `catalog.xsd` | Exact match — these are provider contract fields |
| `responseCode == 0` means success | `CatalogResponse.isSuccess()` returns `responseCode == 0` | Exact match |
| Token expiry cascades to handles | `HandleCursorCache` parent-child cascade | Structural match |

---

## Example 2: IP-Bound Token with Rate Limiting and Redis

### Overview

A provider integration requires the consumer to obtain a security token from their OAuth provider before invoking the core business APIs:

1. Issued tokens are IP-bound, valid for 24 hours
2. Subject to a rate limit of maximum 24 tokens per 24-hour period
3. Expired tokens must be automatically removed from the cache
4. A newly generated valid token should be associated with the corresponding IP key

Akana has implemented a solution using Redis to cache tokens per IP address.

### Request Shape A: PUT with Query Parameters

```
curl --location --request PUT \
  "${REST-DOMAIN}/v1/auth/login?user=${USER_NAME}&pass=${PASSWORD}&brandID=${BRAND_ID}" \
  --header 'Accept: */*'
```

### Request Shape B: POST with JSON Body

```
curl -X 'POST' \
  '${REST-DOMAIN}/v1/auth/login' \
  -H 'accept: */*' \
  -H 'Content-Type: application/json' \
  -d '{
    "username": "${USER_NAME}",
    "password": "${PASSWORD}",
    "brandID": "${BRAND_ID}"
  }'
```

### Response

```json
{
  "accessToken": "eyJhbGciOiJIUzUxMiJ9.....",
  "tokenType": "BEARER",
  "expiresIn": "2021-04-20T13:13:15.686Z"
}
```

### Mapping to Codebase

| Customer Spec | Codebase Implementation | Notes |
|---------------|------------------------|-------|
| PUT with query params (`user`, `pass`, `brandID`) | `LegacyFetchClient.fetchViaPut()` with `account`, `region`, `brandID` | Same shape, field names re-skinned from auth to business domain |
| POST with JSON body (same fields) | `LegacyFetchClient.fetchViaPost()` with JSON `{"account","region","brandID"}` | Same dual-shape pattern |
| `accessToken` in response | `cacheKey` in `FetchResponse` | Field name re-skinned |
| `tokenType` in response | Not present in `FetchResponse` | Dropped in re-skin |
| `expiresIn` as ISO-8601 string | `FetchResponse.expiresIn` as raw String | Preserved as-is |
| ISO timestamp `"2021-04-20T13:13:15.686Z"` | `IsoExpiryParser` with `SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSSZ")` | Z-handling bug intentionally preserved |
| IP-bound, max 24 per 24h | `IpBoundQuotaCache.tryAcquire(ip)` — 24 per IP, rolling 24h | Exact match |
| Rolling window (not calendar day) | Timestamp pruning: `cutoff = now - WINDOW_MILLIS` | Exact match |
| Redis for per-IP caching | `JedisPool` field + `jedis.get()`/`jedis.setex()` shapes (not connected) | Shape preserved, actual storage is in-memory HashMap |
