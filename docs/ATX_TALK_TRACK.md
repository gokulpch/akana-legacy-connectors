# ATX Talk Track — Conceptual Framing & Objection Handling

**Audience**: customer stakeholders (technical leadership, architects, engineering managers)
**Purpose**: Frame the problem correctly, set boundaries, handle objections

---

## Framing the Problem: Connector Modernization vs. Java Modernization

### The Wrong Frame
> "We need to upgrade our Akana connectors from Java 8 to Java 17 and replace old libraries."

This frame leads to solutions like:
- OpenRewrite to upgrade syntax
- Dependency-check to flag CVEs
- SonarQube to identify code smells
- Manual refactoring by engineers with a checklist

**Problem**: None of these tools understand **connector integration contracts**. They can change syntax. They cannot preserve "when parent session expires, invalidate all child cursors immediately" because they don't know that invariant exists.

### The Right Frame
> "We need to modernize the **implementation** of 32 custom integration connectors while preserving their **contracts** with external providers."

This frame requires:
- **Comprehension**: What does this connector do? What are the critical behaviors?
- **Invariant detection**: Which behaviors are incidental (StringBuffer vs. StringBuilder) and which are contract-critical (responseCode == 0 means success)?
- **Preservation**: How do we replace a hand-rolled cache with Caffeine while keeping the cascade logic?
- **Validation**: How do we prove the modernized code honors the same invariants?

**Solution**: ATX is purpose-built for this. It's not a syntax upgrade tool. It's a **semantic transformation tool** for integration code.

---

## What ATX Uniquely Does on Akana Bundles

### 1. Multi-Artifact Reasoning
Akana connectors are not just Java. They are:
- Java (business logic, cache, HTTP clients)
- WS-Policy XML (timeout, rate limits, fault mapping)
- WSDL (SOAP contracts)
- XSD (message schemas)
- OSGi manifests (bundle wiring)
- Properties files (endpoints, credentials)

**ATX reads all of these together** and builds a semantic graph. It knows that:
- The timeout in `catalog-sync.xml` line 20 is read by `PolicyXmlReader.readTimeoutMillis()` line 67
- The `responseCode` field in `catalog.xsd` line 31 must match the field name in `CatalogResponse.java` line 18 (INV-CS-02)
- The fault mapping rule in the policy XML is enforced in `CatalogSyncPolicyHandler.handleRequest()` line 91

A pure Java analysis tool wouldn't connect these dots.

### 2. Pattern Recognition Beyond Syntax
ATX recognizes **integration patterns** that are semantic, not syntactic:
- **Chained calls**: REST → extract handle → SOAP using handle (INV-CS-01)
- **Cache cascade**: Parent expiry triggers child invalidation (INV-CS-04)
- **Dual request shapes**: Two HTTP verbs for the same logical operation (INV-PF-01)
- **Rolling-window quota**: Timestamp pruning with 24h sliding window (INV-PF-03)

These patterns are expressed across multiple classes and methods. ATX detects them by tracing **data flow** (where does the handle go?) and **control flow** (what triggers child invalidation?).

### 3. Invariant Extraction & Test Generation
ATX doesn't just document invariants. It **generates tests that prove them**:
- INV-CS-04 (cache cascade) → Test creates parent with short TTL, children with long TTL, waits for parent expiry, asserts children are invalidated
- INV-CS-02 (responseCode == 0) → Test mocks SOAP response with responseCode=0, asserts success; responseCode=1, asserts failure
- INV-PF-03 (rolling window) → Test records 24 timestamps, waits 25 hours, records one more, asserts count is 1 (old ones pruned)

These are **behavioral tests**, not unit tests of methods. They validate the **contract**.

### 4. Modernization with Fidelity
When ATX replaces `HashMap` with `Caffeine`, it:
1. Identifies the cascade invariant in `HandleCursorCache.getHandle()` line 58
2. Proposes Caffeine with a `removalListener` that replicates the cascade
3. Generates a test that fails if the cascade breaks
4. Shows you a diff with comments explaining the invariant preservation

**Fidelity** means the modernized code behaves identically to the legacy code for all contract-critical behaviors, even if the implementation is radically different.

---

## The Fidelity Argument

Enterprise Akana connectors handle **17-24 million API calls per day** across 13 clusters. A silent behavioral regression — like "forgot to invalidate child cursors when parent expires" — could manifest as:
- Stale data served to customers
- Quota bypass (fetching with expired tokens)
- Memory leaks (cursors never evicted)

**Manual refactoring risk**: Engineer upgrades the cache, doesn't realize the cascade is intentional, doesn't test for it, ships. Regression discovered in production weeks later.

**ATX approach**: ATX detects the cascade as an invariant, encodes it in a test, and makes the test fail if you break it. The test is **documentation that runs**.

Fidelity = confidence that the modernized code honors the original contract.

---

## The Scale Argument

| **Scenario** | **Manual Refactoring** | **ATX-Assisted** |
|--------------|------------------------|------------------|
| **Comprehension** | 1-2 days per connector (engineer reads code, draws diagrams, asks questions) | 1-2 minutes per connector (ATX ingests, analyzes) |
| **Planning** | 2-3 days per connector (engineer designs refactoring, writes plan) | 1 hour per connector (review ATX-generated plan) |
| **Execution** | 1-2 weeks per connector (code, test, debug) | 2-4 hours per connector (review diffs, approve, validate tests) |
| **Validation** | Manual testing, hope for the best | Generated tests + manual integration tests |
| **Total for 32 connectors** | **16-24 engineer-months** (sequential) | **4-6 weeks calendar time** (parallel review, small team) |

**Key insight**: ATX parallelizes comprehension and planning. All 32 connectors analyzed simultaneously. You review plans in priority order. You execute transformations with HITL, approving diffs as ATX generates them.

**Risk reduction**: With manual refactoring, the 23rd connector gets the same care as the 1st (fatigue, copy-paste errors). ATX applies the same rigor to all 32.

---

## The Boundary Argument: What ATX Is NOT Being Asked to Do

To set expectations correctly, clarify what ATX is **not** doing in this engagement:

### ❌ ATX is NOT rewriting business logic
If your connector has complex business rules (e.g., "apply discount if customer is in region X and brandID starts with 'PREM'"), ATX preserves that logic as-is. It doesn't rewrite algorithms. It modernizes **infrastructure** (HTTP clients, caches, parsers).

### ❌ ATX is NOT migrating you off Akana
You're still running Akana. The connectors still deploy as OSGi bundles. ATX is modernizing the **code inside the bundle**, not replacing the platform.

If you later decide to migrate to Kong or AWS API Gateway, that's a separate engagement. ATX can help with that too, but it's a different problem (platform migration vs. code modernization).

### ❌ ATX is NOT auto-generating new connectors from scratch
ATX is a **transformation** tool, not a **generation** tool. You give it existing code. It comprehends, plans, and transforms. It doesn't write a new connector from a WSDL alone.

(Though ATX *can* generate code within the transformation — e.g., generating JAXB classes from WSDL — but the orchestration logic already exists.)

### ❌ ATX is NOT a black-box code rewriter
ATX works in **human-in-the-loop mode**. Every change requires your approval. You review diffs, you decide whether to accept ATX's proposal or edit it. ATX is a **co-pilot**, not an autopilot.

---

## Anticipated Objections & Responses

### Objection 1: "This is just a Java upgrade — OpenRewrite does that."

**Response**:
OpenRewrite can upgrade `Date` to `Instant` and `StringBuffer` to `StringBuilder`. That's syntax. It cannot:
- Detect that "when parent handle expires, invalidate all child cursors immediately" is a critical invariant
- Propose a Caffeine removal listener strategy to preserve that invariant
- Generate a test that fails if the cascade breaks

The value of ATX is **semantic preservation** during transformation. Syntax upgrades are table stakes. The hard part is preserving behaviors that aren't documented, aren't tested, and are encoded implicitly in control flow across multiple classes.

If OpenRewrite could do this, you wouldn't need 16 engineer-months to refactor 32 connectors. You'd run a script and be done in a day. The reason you can't is because **integration patterns are not syntactic**.

---

### Objection 2: "Show us on real code."

**Response**:
Fair. The code you're seeing today is synthetic, but it's based on your actual examples. The patterns are real, the invariants are real, the smells are real. We re-skinned the domain verbs to avoid exposing your auth flows in a demo.

**Next step**: You provide us 2-3 actual connectors (anonymized if needed). We run ATX comprehension and deliver analysis reports back to you. You validate: "Did ATX correctly identify the invariants?" If yes, we proceed to transformation on one connector. If no, we iterate.

We're proposing a **pilot** precisely because we want you to see ATX on your real code before committing to 32 connectors.

**Timeline**: Give us the connectors today, we deliver analysis reports in 2-3 days. Review meeting next week.

---

### Objection 3: "Our connectors are too custom for any tool."

**Response**:
Customization is exactly why you need ATX. If your connectors were vanilla JAX-WS or Spring Boot REST, you could use off-the-shelf migration tools. But you have:
- Hand-rolled caches with cascade logic
- Dual request shapes for the same operation (PUT vs. POST)
- IP-bound rolling-window quotas with timestamp pruning
- Chained REST→SOAP flows with handle passing
- Policy XML driving Java behavior

These are **bespoke integration patterns**. A generic tool would miss them. ATX is purpose-built to handle exactly this: comprehending custom patterns, extracting invariants, and preserving them through transformation.

The more custom your code, the more value ATX provides, because the more likely a human refactoring misses an implicit invariant.

---

### Objection 4: "What about the policy XML semantics?"

**Response**:
Great question. The WS-Policy XML in your connectors is doing two things:

1. **Configuration**: Timeout values, rate limits, endpoint URLs. ATX's recommendation is to externalize these to Spring Boot `application.yml` or environment variables. The semantics are preserved — the Java code still reads a timeout and applies it to the HTTP client — but the source of truth moves from XML to YAML.

2. **Fault mapping**: Rules like "providerCode=0 means success, all others mean failure." ATX detects these rules in the XML, traces how they're enforced in the Java handler (e.g., `if (!response.isSuccess()) throw exception`), and preserves that logic. The fault mapping might move from XML to Java constants or a `@ConfigurationProperties` class, but the **behavior** is identical.

If you have custom WS-Policy assertions that are Akana-specific (beyond timeout and fault mapping), we'd need to see those to assess. But for the examples you've shown us, ATX handles the semantics correctly.

---

## Closing Frame: Connector Modernization at Scale

The 32 custom connectors represent **institutional knowledge**:
- How to talk to Provider X's SOAP API with session handles
- How to enforce per-IP quotas with rolling windows
- How to handle cache cascades without leaking cursors
- How to parse ISO timestamps with workarounds for provider quirks

That knowledge is **encoded in legacy code**, not documented. Engineers who wrote it may have left. New engineers inherit it, are afraid to touch it, and add duct tape instead of refactoring.

**ATX's role**: Extract that knowledge (the invariants), encode it in tests, and modernize the implementation. The result is:
- Code that's easier to maintain (no StringBuffer, no synchronized HashMap spaghetti)
- Behavior that's proven correct (tests validate invariants)
- Knowledge that's preserved (tests are living documentation)

This is **technical debt paydown** at scale, with fidelity, in weeks instead of months.

---

**End of Talk Track**
