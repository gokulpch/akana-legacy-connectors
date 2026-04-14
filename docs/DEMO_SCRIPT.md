# ATX Live Demo Script — Akana Legacy Connectors

**Audience**: customer stakeholders
**Duration**: 20-25 minutes
**Presenter**: AWS Solutions Architect
**Environment**: ATX console with this repository pre-loaded

---

## Pre-Demo Setup

- [ ] Clone repository to local machine
- [ ] Verify Maven build succeeds (`mvn clean package -DskipTests`)
- [ ] Open ATX console, authenticate
- [ ] Have repository root open in file explorer
- [ ] Browser tabs: this script, repo README.md, catalog-sync README.md
- [ ] Screen share resolution set to 1920x1080 for readability

---

## Step 1: Set Context (2 minutes)

### Action
Open `README.md` in repository root. Scroll to "What This Repository Is" section.

### What to Say
> "Good morning. Today I'm going to show you AWS Transform Custom — or ATX — working on a synthetic version of your Akana custom connector code. Before we dive in, I want to be crystal clear about what you're looking at.
>
> This repository contains two mock Akana OSGi bundles that we built based on the two examples you shared with us. We've re-skinned the authentication flows as business flows — catalog sync and provider fetch — but the **structural patterns, the cache logic, the technical debt, and most importantly the invariants are identical** to what you sent us.
>
> This is not real production code. But it's not toy code either. Every pattern here came from your examples. The parent-child cache cascade, the dual request shapes, the SimpleDateFormat bug — all of it is real."

### Point At
- README "Provenance" section
- The sentence: "Authentication verbs → Business verbs. Same patterns, same smells, same invariants."

### Expected Response
Nods of understanding. Possibly: "How did you preserve the invariants?" (Good segue to Step 2.)

---

## Step 2: Load Repository into ATX (3 minutes)

### Action
1. In ATX console, click **"New Analysis"**
2. Select **"Upload Repository"** or point to GitHub URL (depending on ATX interface)
3. Set analysis scope: **"Full comprehension + modernization plan"**
4. Click **"Start Analysis"**
5. Wait for ATX to ingest codebase (30-60 seconds)

### What to Say
> "I'm now loading the entire repository into ATX. What ATX is doing right now is not just scanning files — it's building a semantic graph of your codebase. It's reading the Java, the XML policy files, the WSDL, the Maven POMs, and understanding how they all connect.
>
> In a real engagement, you'd point ATX at your actual 32 connectors. We'd start with one or two, let ATX comprehend them, review the plan together, and then scale. For today, we're going to focus on the catalog-sync connector first, then quickly show provider-fetch to demonstrate breadth."

### Point At
- ATX progress indicator showing file ingestion count
- If ATX shows a visualization (dependency graph, package structure), highlight it

### Expected Response
"How long does this take on real code?" → Answer: "Depends on size. A single connector like yours — 10-15 classes, some XML — usually 1-2 minutes for comprehension. The 32 connectors in parallel would take under 30 minutes to comprehend in batch."

---

## Step 3: ATX Comprehension — Catalog Sync (5 minutes)

### Action
1. Navigate to **catalog-sync-connector** analysis results in ATX
2. Open **"Comprehension Summary"** or equivalent view
3. Ask ATX (via chat or prompt): *"Describe the catalog-sync-connector. What is its purpose, what patterns does it use, and what are the critical invariants that must be preserved during modernization?"*

### What to Say
> "Let's see what ATX understood. I'm asking it a natural-language question: 'Describe the catalog-sync connector, its patterns, and the invariants that must be preserved.'
>
> Watch what happens. ATX isn't just pattern-matching keywords. It's reasoning about the **flow**: REST call fetches a handle, SOAP call uses that handle. It's identifying the **cache cascade**: when a parent session expires, child cursors must be invalidated immediately. And it should call out the **exact field names** — responseCode, handle, locale, newAlert — because those are part of the contract with the provider."

### Point At
- ATX response text as it streams in
- Specifically highlight when ATX mentions:
  - **INV-CS-01**: "Two-step chained call pattern"
  - **INV-CS-04**: "Parent-child TTL cascade with immediate invalidation"
  - **INV-CS-05**: "Hand-rolled synchronized HashMap cache"

### Expected ATX Response (Paraphrased)
> "The catalog-sync-connector implements a two-step REST-to-SOAP integration pattern. First, it fetches a session handle via REST. Second, it calls a SOAP operation `startCatalogSessionWithHandle` using that handle to retrieve paged catalog data.
>
> Critical invariants:
> - **Chained call ordering**: The SOAP call depends on the handle from the REST call.
> - **Response success condition**: `responseCode == 0` indicates success. Field name must be exact.
> - **Required response fields**: `handle`, `locale`, `newAlert` (exact names).
> - **Cache cascade**: Session handles are stored with TTL. Paged cursors are derived from handles and also have TTL. When a parent handle expires or is evicted, all child cursors **must be invalidated immediately**, even if their TTL has not elapsed.
> - **Hand-rolled cache**: Current implementation uses synchronized HashMap. Replacement must preserve cascade semantics.
>
> Legacy debt: Apache HttpClient 3.1, StringBuffer SOAP construction, DOM parsing, verbose exception handling, no test coverage."

### What to Say (After ATX Response)
> "Notice ATX didn't just say 'there's a cache.' It understood the **cascade invariant** — that children must be invalidated when the parent expires. That's not in a comment. That's not in a config file. ATX inferred it by reading the `getHandle()` method and seeing the call to `invalidateChildrenOfInternal()` inside the expiry check.
>
> If we handed this code to a junior engineer and said 'replace the HashMap with Caffeine,' they might miss that. ATX won't."

### Expected Response
"Can it generate a modernization plan based on this?" → Perfect segue to Step 4.

---

## Step 4: Review Modernization Plan (4 minutes)

### Action
1. In ATX, navigate to **"Modernization Plan"** for catalog-sync-connector
2. Expand plan sections (or ask ATX to generate if not auto-generated)
3. Scroll through recommendations

### What to Say
> "Now let's look at the modernization plan ATX generated. This isn't a generic 'upgrade to Java 17' plan. This is a **connector-specific** transformation plan that preserves your invariants."

### Point At
ATX plan should include sections like:

#### **1. Replace Hand-Rolled Cache with Caffeine**
- **Current**: `HandleCursorCache` with synchronized HashMap
- **Proposed**: Caffeine `Cache<String, SessionHandle>` + `Cache<String, CatalogCursor>` with `removalListener`
- **Invariant preservation**: Register a removal listener on parent cache. When parent entry is evicted (expiry OR manual), listener invalidates all child cursors via `cache.invalidateAll(childKeys)`
- **Test**: Unit test verifies cascade behavior with mock TTLs

#### **2. Replace Apache HttpClient 3.1 with OkHttp or Spring WebClient**
- **Current**: HttpClient 3.1 (EOL 2007) with verbose try/finally
- **Proposed**: OkHttp 4.x with try-with-resources
- **Invariant preservation**: Timeout from policy XML flows to OkHttp client builder
- **Test**: Integration test mocks provider endpoints

#### **3. Replace StringBuffer SOAP Construction with JAX-WS Proper Binding**
- **Current**: Hand-rolled SOAP envelope via StringBuffer concatenation
- **Proposed**: Generate Java classes from WSDL using `wsimport`, use JAX-WS client
- **Invariant preservation**: Exact field names (`responseCode`, `handle`, `locale`, `newAlert`) enforced by generated JAXB classes
- **Test**: Verify unmarshalling from mock SOAP response

#### **4. Replace DOM Parsing with Spring @ConfigurationProperties**
- **Current**: PolicyXmlReader with javax.xml.parsers.DocumentBuilderFactory
- **Proposed**: Externalize config to `application.yml`, bind via `@ConfigurationProperties`
- **Invariant preservation**: Timeout and cache TTL values read at startup, same behavior
- **Test**: Application context test validates bindings

#### **5. Add Unit Tests (Currently None)**
- **Proposed**: JUnit 5 + Mockito tests for:
  - Cache cascade behavior (INV-CS-04)
  - Response field parsing (INV-CS-02, INV-CS-03)
  - Chained call orchestration (INV-CS-01)

### What to Say
> "Look at recommendation #1. ATX isn't just saying 'use Caffeine instead of HashMap.' It's giving us the **specific implementation strategy** for preserving the cascade: use a removal listener on the parent cache.
>
> And look at #5 — ATX knows there are no tests, and it's proposing tests that specifically verify the invariants. These aren't generic 'test the cache' tests. These are 'test that child cursors are invalidated when parent expires' tests."

### Expected Response
"Can ATX generate the code, or just the plan?" → Answer: "ATX can generate the code with human-in-the-loop approval. Let me show you."

---

## Step 5: Execute Transformation with HITL (5 minutes)

### Action
1. In ATX, select **"Execute Transformation"** or equivalent
2. ATX should show a step-by-step execution UI with approval gates
3. Walk through first 2-3 transformations:
   - Replace cache (show diff)
   - Replace HttpClient (show diff)
4. Approve transformations
5. ATX generates code + tests

### What to Say
> "I'm now going to execute the transformation. ATX works in **human-in-the-loop mode**. It's not going to overwrite your code blindly. For each change, it shows me a diff, explains the rationale, and waits for approval.
>
> Here's the cache replacement. Look at the diff. On the left: synchronized HashMap with manual invalidation. On the right: Caffeine with a removal listener. The listener logic explicitly calls `childCache.invalidateAll()` — that's the cascade preserved.
>
> I approve. ATX moves to the next change."

### Point At
- Side-by-side diff in ATX UI
- Highlight the `removalListener` code in the Caffeine version
- Highlight the comment ATX added: `// INV-CS-04: Cascade invalidation when parent expires`

### What to Say (After Approving 2-3 Changes)
> "I'm going to approve the rest in batch for time. In a real engagement, you'd review each change, discuss with your team, maybe tweak the generated code. But the key point is: **ATX is writing code that preserves your invariants**, and it's documenting why."

### Expected Response
"What about the tests?" → Perfect segue to Step 6.

---

## Step 6: Review Generated Tests (3 minutes)

### Action
1. Navigate to generated test files (e.g., `HandleCursorCacheTest.java`)
2. Open test method `testParentExpiryInvalidatesChildren()`
3. Show test execution output (if ATX runs tests inline, or show Maven surefire results)

### What to Say
> "Here's the test ATX generated for the cache cascade. Let me walk through it:
>
> 1. Create a cache with parent TTL of 2 seconds, child TTL of 10 seconds
> 2. Store a parent handle
> 3. Store 3 child cursors derived from that parent
> 4. Wait 3 seconds (parent expires, children still valid by TTL alone)
> 5. Try to retrieve a child cursor
> 6. **Assert it returns null** — because the parent expired, triggering cascade invalidation
>
> This test is **proving** that INV-CS-04 is preserved. If someone later refactors the cache and breaks the cascade, this test fails."

### Point At
- Test method code
- The assertion: `assertNull(cache.getCursor(...))` with comment `// INV-CS-04: Child invalidated by parent expiry`

### Expected ATX Behavior
If ATX can run tests: show green checkmarks. If not: show generated test code and explain it would be run via Maven.

### Expected Response
"This is just one connector. What about the other 31?" → Segue to Step 7.

---

## Step 7: Quick Pass on Provider Fetch (3 minutes)

### Action
1. Switch to **provider-fetch-connector** analysis in ATX
2. Ask ATX: *"Summarize the provider-fetch connector invariants."*
3. Highlight 2-3 key differences from catalog-sync

### What to Say
> "Let me quickly show you the second connector to demonstrate breadth. Provider-fetch has a completely different set of invariants.
>
> ATX identified:
> - **Dual request shapes** (PUT with query params, POST with JSON body) for the same logical operation. ATX recommends consolidating into a single handler with a strategy pattern.
> - **IP-bound rolling-window quota**: max 24 fetches per IP per 24 hours, with timestamp pruning. ATX recommends Resilience4j RateLimiter while preserving the 24-hour window semantics.
> - **ISO-8601 parsing bug**: SimpleDateFormat pattern doesn't handle trailing 'Z' correctly. ATX detects this, explains the bug in a comment, and proposes Java 8+ DateTimeFormatter.ISO_INSTANT as the fix.
> - **Jedis reference shape**: Jedis 2.x imported but not connected. ATX flags this as dead code and recommends either wiring up real Redis or removing the references.
>
> Same process: comprehension → plan → transformation with HITL → tests."

### Point At
- ATX response mentioning INV-PF-01, INV-PF-04
- If ATX generated a fix for the SimpleDateFormat bug, show the before/after

### Expected Response
"How long would this take for all 32 connectors?" → Answer in Step 8.

---

## Step 8: Scale Argument & Close (3 minutes)

### Action
Stay on screen showing both connectors or return to repo README.

### What to Say
> "Let's talk about scale. You have 32 custom connectors in production. Each one has its own invariants — some have cache cascades like catalog-sync, some have quota logic like provider-fetch, some have SOAP orchestration, some have retry loops with circuit breakers.
>
> **Manual refactoring**: If your team tackles these one by one, assuming 2 weeks per connector — that's 16 engineer-months. And that's assuming zero mistakes, which is unrealistic when you're dealing with invariants that aren't documented.
>
> **ATX approach**:
> - **Comprehension**: Batch-load all 32 connectors into ATX. Comprehension runs in parallel. 30-60 minutes total.
> - **Planning**: ATX generates 32 modernization plans. You review in priority order — start with the most critical connectors. 1-2 days.
> - **Transformation**: Execute with HITL. Review diffs, approve changes, run tests. Assuming 4 hours per connector with review cycles, that's 128 hours — roughly **3-4 weeks of calendar time** with a small team reviewing in parallel.
> - **Validation**: Generated tests run in CI. You add integration tests for end-to-end provider interactions.
>
> **Net**: 4-6 weeks calendar time with ATX vs. 16 months manual. And critically, **ATX doesn't forget invariants**. It encodes them in tests. A human might miss the cascade on connector #23. ATX won't."

### Point At
- README "Scale" section at the bottom
- The line: "Manual refactoring at 2 weeks per connector = 16 engineer-months."

### What to Say (Final Close)
> "One last point. This demo is **not** about upgrading Java syntax. OpenRewrite can do that. This is about **connector modernization** — understanding the integration contracts with your external providers, preserving the semantics of those contracts, and modernizing the implementation without breaking the handshake.
>
> That's what ATX uniquely does. It understands 'when parent expires, invalidate children immediately' as a business rule, not just a code pattern. And it preserves that rule through transformation.
>
> Questions?"

### Expected Response
Objections or clarifying questions. Refer to **[ATX_TALK_TRACK.md](ATX_TALK_TRACK.md)** for handling.

---

## Anticipated Questions & Quick Answers

| **Question** | **Answer** |
|--------------|------------|
| "Can ATX handle WSDL changes if the provider updates the schema?" | ATX can detect schema drift by comparing old vs. new WSDL and flag breaking changes. You'd still need to decide how to handle the drift, but ATX highlights it. |
| "What if our connector has business logic mixed with HTTP calls?" | ATX separates concerns as part of modernization — extracts business logic into service classes, keeps HTTP handling in client classes. Preserves behavior, improves testability. |
| "Do we need to give ATX access to our production systems?" | No. ATX analyzes code statically. You give it the Git repo. No runtime access, no production data. |
| "Can we customize the modernization strategy?" | Yes. ATX generates a plan. You can edit the plan (e.g., "use RestTemplate instead of OkHttp") and re-run. HITL means you're in control. |

---

## Post-Demo Next Steps

1. **Customer provides 2-3 actual connectors** (anonymized if needed) for ATX pilot
2. **AWS runs comprehension** and delivers analysis reports + modernization plans
3. **Joint review session** with customer engineers to validate invariant detection
4. **Execute transformation on 1 connector** with full HITL, deliver modernized code + tests
5. **Customer validates** in test environment, provides feedback
6. **Scale to remaining 31 connectors** if pilot succeeds

---

**End of Demo Script**
