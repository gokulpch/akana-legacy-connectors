# ATX Custom Execution Guide — Step by Step

This guide walks through every command and prompt to migrate Akana OSGi API gateway connector bundles to standalone Spring Boot services using AWS Transform Custom.

The goal: Remove all Akana/OSGi platform dependencies, preserve all API integration contracts with external providers, modernize the Java implementation, and scale across 32 connectors with continual learning.

---

## Prerequisites

1. ATX CLI installed (`atx --version` to verify)
2. AWS credentials configured with `AWSTransformCustomFullAccess` policy
3. Region set to `us-east-1` or `eu-central-1`
4. The `akana-legacy-connectors` repo is a valid Git repo with clean state
5. Java 8+ and Maven 3.x available (for build validation)
6. The `document_references/` folder exists with all 5 reference docs

```bash
atx --version
aws configure get region
git status
mvn --version
ls document_references/
```

---

## Step 1: Start ATX Interactive Session

Start in interactive conversational mode. Do NOT use `-x` — you want to guide the agent and observe its comprehension.

```bash
atx -t
```

The `-t` flag trusts all tools so you don't get prompted for every file read.

---

## Step 2: Tell the Agent to Create a New Transformation

When the agent asks what you'd like to do, type:

```
I want to create a new custom transformation definition.
```

The agent will ask what kind of transformation. Respond with:

```
I need to migrate legacy Akana API gateway connector bundles to standalone, vendor-neutral modern Java services. The goal is to completely decouple from the Akana OSGi platform while preserving all API integration contracts with external providers.

These connectors implement complex API integration patterns — chained multi-step REST-to-SOAP flows, parent-child cache cascading with session lifecycle dependencies, dual coexisting HTTP request shapes for backward compatibility, IP-bound rolling-window rate limiting, and provider-specific timestamp handling.

CRITICAL: This is NOT a Java version upgrade. Each connector is a multi-artifact API integration contract where business logic is encoded across Java code, WS-Policy XML configuration, WSDL service definitions, XSD schemas, REST descriptors, and OSGi manifests. The Akana platform artifacts (BundleActivator, bundle-descriptor.xml, deployment.xml, MANIFEST.MF, WS-Policy XML, PolicyHandler base class) must be removed and replaced by Spring Boot equivalents. But the provider API contracts (WSDL, XSD, field names, dual HTTP shapes, fault mapping) must survive unchanged.

There are 12 specific business invariants that span across these artifact types. For example, a single field name "responseCode" appears in the XSD schema, the Java model, the SOAP response parser, and the WS-Policy fault mapping XML — four artifacts enforcing one contract. Changing it in Java without updating the others breaks the integration silently.

The transformation must:
1. Remove all Akana/OSGi platform artifacts and dependencies
2. Replace Akana lifecycle, config, and registration with Spring Boot equivalents
3. Preserve all external provider API contracts (WSDL, XSD, field names, dual shapes)
4. Modernize Java implementation patterns while preserving 12 cross-artifact invariants
5. Validate that API integration contracts are intact after migration

I have detailed reference documents covering the invariants, the customer's original provider specifications, the target architecture, and a complete artifact-to-invariant map.
```

---

## Step 3: Provide Reference Documents

The agent will ask for reference materials. Provide the directory:

```
Take a look at the documentation here: /full/path/to/akana-legacy-connectors/document_references/
```

IMPORTANT: Replace `/full/path/to/akana-legacy-connectors/` with the actual absolute path on disk.

Or provide files individually:

```
Here are the reference documents. Please read all of them before generating the transformation definition:

/full/path/to/akana-legacy-connectors/document_references/PROJECT_BRIEF.md
/full/path/to/akana-legacy-connectors/document_references/INVARIANT_CATALOG.md
/full/path/to/akana-legacy-connectors/document_references/CUSTOMER_SPEC.md
/full/path/to/akana-legacy-connectors/document_references/TARGET_STATE.md
/full/path/to/akana-legacy-connectors/document_references/ARTIFACT_MAP.md
```

Wait for the agent to read and process all five documents. Answer any clarifying questions based on the reference doc content.

---

## Step 4: Review the Generated Transformation Definition

The agent generates a `transformation_definition.md`. Review it for:

**Must have — Akana platform removal:**
- Instructions to remove all Akana/OSGi artifacts (BundleActivator, bundle-descriptor.xml, deployment.xml, MANIFEST.MF, PolicyHandler, PolicyXmlReader, WS-Policy XML files)
- Instructions to remove all Akana/OSGi dependencies from POMs
- Instructions to replace with Spring Boot equivalents (lifecycle, config, registration)

**Must have — Provider contract preservation:**
- Instructions to retain WSDL and XSD as codegen sources
- Instructions to preserve exact field names (responseCode, handle, locale, newAlert)
- Instructions to preserve dual PUT/POST shapes
- Instructions to preserve fault mapping logic

**Must have — Cross-artifact comprehension:**
- Instructions to read ALL artifact types (Java, XML, XSD, WSDL, REST descriptors) — not just Java
- Instructions to trace data flows across artifact boundaries
- All 12 invariants referenced with their cross-artifact dependencies

**Must have — Invariant-aware modernization:**
- Cache replacement must preserve cascade (not just swap HashMap for ConcurrentHashMap)
- Dual shapes must both survive (not "consolidate duplicates")
- Timestamp fix must be validated against provider format
- Config values must match original WS-Policy XML values exactly

If the definition treats this as a Java-only upgrade, provide feedback:

```
The transformation definition is missing the Akana platform removal. It needs to:
1. Remove all Akana/OSGi artifacts: BundleActivator, bundle-descriptor.xml, deployment.xml, MANIFEST.MF, PolicyHandler base class, WS-Policy XML files, PolicyXmlReader classes
2. Remove all Akana/OSGi dependencies from POMs (org.osgi.core, com.akana.policy)
3. Replace with Spring Boot: @SpringBootApplication, @ConfigurationProperties + application.yml, @Service registration
4. But PRESERVE provider contracts: retain WSDL/XSD, preserve field names, keep dual shapes, maintain fault mapping

This is a platform migration (Akana → standalone), not just a Java upgrade.
```

Iterate until the definition demonstrates multi-artifact comprehension, not just Java refactoring.

---

## Step 5: Save as Draft

Once satisfied:

```
Save this transformation as a draft named akana-connector-modernization.
```

Or manually:

```bash
atx custom def save-draft \
  -n akana-connector-modernization \
  --description "Migrate Akana OSGi API gateway connectors to standalone Spring Boot services, removing all Akana/OSGi dependencies while preserving 12 cross-artifact API integration invariants" \
  --sd ./transformation-definition-directory
```

Note the version number returned.

---

## Step 6: Execute Against the Demo Repo

Run the transformation interactively:

```bash
atx custom def exec \
  -n akana-connector-modernization \
  -p /full/path/to/akana-legacy-connectors \
  -c "mvn clean compile -DskipTests"
```

Replace the path with the actual absolute path.

The agent will:
1. Read all artifact types (Java, XML, XSD, WSDL, REST descriptors, properties, manifests)
2. Trace cross-artifact data flows and detect invariants
3. Propose a transformation plan
4. Ask for approval before executing
5. Apply changes incrementally, committing to Git at each step
6. Run `mvn clean compile -DskipTests` to validate

---

## Step 7: Guide the Agent — Demo Narration Points

This is where you demonstrate ATX's unique capability. Watch for these moments:

**When ATX reads XSD alongside Java (the key "aha" moment):**
```
Notice how ATX is correlating the XSD field name "responseCode" with CatalogResponse.getResponseCode() in Java and the fault mapping rule in catalog-sync.xml. That's a three-artifact contract trace. OpenRewrite would rename the Java field and call it done — missing the XSD and XML entirely. The SOAP unmarshalling would fail silently in production.
```

**When ATX encounters the cache and detects cascade logic:**
```
ATX detected that this isn't just a HashMap — it has parent-child cascade invalidation. When a parent session handle expires, all child cursors are removed immediately. This is a session lifecycle invariant that prevents stale API calls with expired credentials. SonarQube would flag "use ConcurrentHashMap" and miss the cascade entirely.
```

**When ATX encounters the dual PUT/POST methods:**
```
ATX traced these two methods back to fetch-rest.xml where both PUT and POST are declared on the same path. It recognizes this as intentional backward compatibility, not code duplication. A linter would suggest consolidating them — which would break every client using POST.
```

**When ATX encounters the SimpleDateFormat bug:**
```
ATX flagged this as a provider timestamp format quirk, not just a code smell. The format string doesn't handle the trailing "Z" in the provider's ISO-8601 response. The fix is Instant.parse(), but ATX knows WHY the bug existed — it's tied to the provider's specific timestamp format. An engineer might "fix" it differently and break the parsing.
```

**When ATX reads WS-Policy XML config:**
```
ATX traced the timeout value from the WS-Policy XML element through the DOM parser into the handler and finally to the HTTP client connection timeout. That's a config flow across three artifact types. When modernizing the config source, ATX preserves the same value, same semantic meaning, and same application point.
```

---

## Step 8: Review Results

After execution:

```bash
git log --oneline
git diff HEAD~5..HEAD --stat
```

The key question is: did the migration succeed on both fronts — Akana removed AND API contracts preserved?

```bash
# Akana platform removed?
grep -r "org.osgi" --include="*.java" --include="*.xml"          # should return nothing
grep -r "BundleActivator\|PolicyHandler" --include="*.java"       # should return nothing
ls */src/main/resources/akana/                                     # should be gone or empty

# Provider API contracts preserved?
grep -r "responseCode" --include="*.java" --include="*.xsd" --include="*.xml"
grep -r "startCatalogSessionWithHandle" --include="*.java" --include="*.wsdl"
grep -r "fetchViaPut\|fetchViaPost" --include="*.java"

# Invariant-specific checks
grep -r "RemovalListener\|removalListener\|invalidate" --include="*.java"  # cascade
grep -r "Instant.parse\|ISO_INSTANT" --include="*.java"                     # timestamp fix
```

---

## Step 9: Check Agent Minutes

During or after the session:

```
/usage
```

Note this for cost estimation when scaling to 32 connectors.

---

## Step 10: Review and Approve Knowledge Items

ATX extracts knowledge items — patterns it learned from this execution:

```bash
atx custom def list-ki -n akana-connector-modernization
```

Review each one:

```bash
atx custom def get-ki -n akana-connector-modernization --id <knowledge-item-id>
```

Enable items that capture cross-artifact patterns:

```bash
atx custom def update-ki-status \
  -n akana-connector-modernization \
  --id <knowledge-item-id> \
  --status ENABLED
```

Expected knowledge items from this codebase:
- Cache cascade pattern: when replacing synchronized HashMap, check for parent-child invalidation
- Dual HTTP shape detection: when REST descriptor declares multiple methods on same path, preserve all
- Provider timestamp quirks: SimpleDateFormat bugs may be provider-specific workarounds
- Cross-artifact field contracts: field names in XSD schemas are provider-owned, never rename without schema validation

---

## Step 11: Publish

```bash
atx custom def publish \
  -n akana-connector-modernization \
  --description "Migrate Akana OSGi connectors to standalone Spring Boot services preserving API integration invariants" \
  --sd ./transformation-definition-directory
```

---

## Step 12: Scale to Remaining Connectors

For subsequent connectors, run the published transformation with learned knowledge:

```bash
# Non-interactive for bulk execution
atx custom def exec \
  -n akana-connector-modernization \
  -p /path/to/next-connector-repo \
  -c "mvn clean compile -DskipTests" \
  -x -t

# Interactive if you want to review
atx custom def exec \
  -n akana-connector-modernization \
  -p /path/to/next-connector-repo \
  -c "mvn clean compile -DskipTests"
```

Each execution feeds continual learning. The agent gets faster and more accurate with each connector because it has seen the patterns before.

---

## Quick Reference

```bash
# 1. Start
atx -t

# 2-4. (Interactive: describe transformation, provide refs, review definition)

# 5. Save draft
atx custom def save-draft -n akana-connector-modernization \
  --description "Akana to standalone Spring Boot migration with invariant preservation" --sd .

# 6. Execute
atx custom def exec -n akana-connector-modernization \
  -p /path/to/akana-legacy-connectors -c "mvn clean compile -DskipTests"

# 7. (Interactive: guide and narrate)

# 8. Review
git log --oneline
git diff HEAD~5..HEAD --stat

# 9. Usage
# /usage during session

# 10. Knowledge items
atx custom def list-ki -n akana-connector-modernization
atx custom def update-ki-status -n akana-connector-modernization --id <id> --status ENABLED

# 11. Publish
atx custom def publish -n akana-connector-modernization \
  --description "Akana to standalone Spring Boot migration with invariant preservation" --sd .

# 12. Scale
atx custom def exec -n akana-connector-modernization \
  -p /path/to/next-connector -c "mvn clean compile -DskipTests" -x -t
```
