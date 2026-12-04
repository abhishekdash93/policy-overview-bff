# AI Working Journal

> Shared with the examiner. The panel scores **how you directed, challenged and overrode** the AI, not whether you used it.
> One entry per meaningful interaction (at least one per phase). Keep the verdicts honest and in your own words.
> Full prompt texts live in `prompts/`.

## Summary

| Phase | Accepted | Challenged | Overrode |
|---|---|---|---|
| 0 Plan | 12 | 1 | 2 |
| 1 Scaffold | | | |
| 2 OpenAPI | | | |
| 3 Database | | | |
| 4 Core | | | |
| 5 API/cross-cutting | | | |
| 6 Tests | | | |
| 7 Docker/perf | | | |
| 8 Caching | | | |
| 9 Kafka | | | |
| 10 Finalise | | | |

---

## Entry template (copy for each entry)

### [Phase N] Short title
- **Prompt:** `prompts/NN-xxx.md` (or a one-line summary of an ad-hoc prompt)
- **What Claude proposed:** 1–3 lines
- **Verdict:** ✅ Accepted / ⚠️ Challenged / ❌ Overrode
- **Why:** your reasoning, in 1–3 lines
- **Outcome / files touched:** …

---

## Example entries (replace with real ones)

### [Phase 4] JPA annotations on the domain model
- **Prompt:** `prompts/04-core-features.md`
- **What Claude proposed:** Put `@Entity` directly on `Policy` in `domain/model` to avoid a separate entity and mapper.
- **Verdict:** ❌ Overrode
- **Why:** That leaks persistence into the domain, which the brief explicitly forbids. I asked for a separate `PolicyEntity` in `infrastructure/persistence` plus a mapper.
- **Outcome / files touched:** `PolicyEntity.java`, `PolicyEntityMapper.java`

### [Phase 4] Summary aggregation in memory
- **Prompt:** ad-hoc: "implement summary"
- **What Claude proposed:** `findAll()` then stream-group in Java.
- **Verdict:** ⚠️ Challenged
- **Why:** That's O(n) memory and slow at real volumes. I asked for GROUP BY projections; Claude produced three JPQL queries.
- **Outcome / files touched:** `SpringDataPolicyRepository.java`

---

## Entries

### [Phase 0] Plan review — scope, consistency and concurrency
> Draft: reword it in your own voice before committing.
- **Prompt:** `prompts/00-plan.md`, then `prompts/00a-apply-decisions.md`
- **What Claude proposed:** flagged a budget conflict and proposed cutting the Kafka UI and DLT, shortening k6 and merging phases 5+6; raised gaps (currency for MY/ID/PH, undefined consumer rules, no optimistic locking, unrecorded mapping choice); suggested `alreadyFlaggedIds`, bounded `days`, singleton containers, a Region enum, a Java 25 codegen spike, multi-value filters; dropped `reason` from the flag request.
- **Verdict:** ⚠️ Mixed. Accepted most of it, overrode the scope cuts and `reason`, and challenged the stale-event idea.
- **Why:**
  - ❌ Scope cuts: time isn't a constraint here; the DLT and Kafka UI are part of how I demonstrate reliability.
  - ⚠️ Stale-event check against `updatedAt`: wrong signal, because `updatedAt` also changes on flag, so valid events would be dropped. I used per-key ordering + a transition table instead (D17, A9).
  - ✅ Optimistic locking: accepted and extended with a conditional bulk UPDATE, so flagging is atomic and tells me which rows were newly flagged (D16).
  - ✅ Region enum: accepted, and applied to Currency too (D15). ✅ Hand-written mappers (D14), singleton containers (D12), toolchain spike (phase 1).
  - ❌ Dropped `reason`: kept it as optional; it's useful context in the event.
- **Outcome / files touched:** `NOTES.md` (D9–D18, A1–A9, Phase 0 review table), `CLAUDE.md`, `docs/IMPLEMENTATION_PLAN.md`, `docs/EVENTS.md`, `docs/DEMO.md`, `prompts/01–10`

### [Phase 0] Consistency re-check after decisions
> Draft by Claude: Verdict and Why are for the developer to write.
- **Prompt:** `prompts/00a-apply-decisions.md`
- **What Claude proposed:** Found no contradictions within D14–D18 / A1–A9, but flagged five conflicts with the plan and prompts: (1) evicting the summary after a flag changes nothing visible, since the summary has no flag-dependent field; (2) prompt 02 asked for 404 on every operation, against A3; (3) `uniqueItems: true` generates a `Set`, so duplicate IDs are silently dropped instead of returning a 400 (A2); (4) the phase 1 health check can't be UP with data-jpa and no DB; (5) minor: `correlationId` missing from the plan's envelope, "same status twice" wording in prompt 09, prompt 05's actuator exposure.
- **Verdict:** TODO(dev)
- **Why:** TODO(dev)
- **Outcome / files touched:** `NOTES.md` (D10, D19, A2), `docs/REQUIREMENTS.md`, `docs/IMPLEMENTATION_PLAN.md`, `prompts/01`, `02`, `04`, `05`, `08`, `09`

### [Phase 1] Java 25 toolchain spike and scaffold
> Draft by Claude: Verdict and Why are for the developer to write.
- **Prompt:** `prompts/01-scaffold.md`
- **What Claude proposed:** Ran a throwaway spike first (openapi-generator 7.28.0, JaCoCo 0.8.16, Surefire/Failsafe 3.5.6 on JDK 25.0.4): all green, class files at version 69, no plugin needed a workaround. Scaffolded on Spring Boot 3.5.16 with every plugin pinned; pinned logstash-logback-encoder to 8.1 because 9.x requires Jackson 3 (Boot 3.5 ships Jackson 2); generated a script-only Maven wrapper with a pinned SHA-256; excluded `DataSourceAutoConfiguration` until phase 3; added a smoke IT proving `/actuator/health` is UP without a DB; noted that the Mockito dynamic-agent warning on JDK 25 will be fixed in phase 6. Also flagged that phase 1 step 2 hadn't been run before phase 2 and asked whether to scaffold first.
- **Verdict:** TODO(dev)
- **Why:** TODO(dev)
- **Outcome / files touched:** `pom.xml`, `mvnw`, `mvnw.cmd`, `.mvn/wrapper/maven-wrapper.properties`, `PolicyOverviewBffApplication.java`, 7 × `package-info.java`, `application.yml`, `.gitignore`, `.env.example`, `PolicyOverviewBffApplicationIT.java`

### [Phase 2] OpenAPI contract and code generation
> Draft by Claude: Verdict and Why are for the developer to write.
- **Prompt:** `prompts/02-openapi.md`
- **What Claude proposed:** Wrote the OpenAPI 3.0.3 spec (4 operations, reusable parameters/responses, 4 enums, RFC 7807 `Problem` with `correlationId`, 404 only on get-by-id, `policyIds` as a List without `uniqueItems`, `flaggedCount` in the summary), validated it and stopped for review before generating. Offered three ways to resolve the generated-vs-domain name clash and recommended `modelNameSuffix=Dto` (developer chose it). Turned off generated support files and set the generator's new JSON-annotation options explicitly so upgrades can't silently change output. Found that springdoc 2.8.17 only serves Swagger UI while its code-derived `/v3/api-docs` is enabled, so disabling it broke the UI; reported it with three options instead of silently re-enabling (developer chose keeping api-docs on, with Swagger UI pointed at the static YAML and an IT asserting that).
- **Verdict:** TODO(dev)
- **Why:** TODO(dev)
- **Outcome / files touched:** `src/main/resources/openapi/policies-api.yaml`, `pom.xml`, `OpenApiDocsConfig.java`, `application.yml`, `PolicyOverviewBffApplicationIT.java`
