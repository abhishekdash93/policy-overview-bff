# NOTES — Decisions & Assumptions

> Written **before** coding (phase 0) and kept current. Examiners read it to see the thinking.
> Each decision has: **what**, **why**, and **the alternative rejected**.
> Scope note: time is **not** a planning constraint for this submission. Scope is driven by quality, not by a clock.

## Decisions

| # | Decision | Why | Alternative considered |
|---|---|---|---|
| D1 | Java 25 (LTS) + Spring Boot 3.5.x | Commercial Insurance stack; latest LTS; Boot 3.5 supports Java 17–25 and is the mature 3.x line, so the plugin ecosystem is stable | Spring Boot 4.x (newer, but a major upgrade with more plugin-compatibility risk); .NET (equally valid; less familiar to me) |
| D2 | SQL Server 2022 in Docker | Brief prefers SQL Server (matches CDP production on Azure SQL), so dev matches prod | PostgreSQL (lighter image, but the brief allows it for local dev only) |
| D2b | Liquibase with **formatted SQL** changesets | Plain, reviewable SQL, plus Liquibase's explicit rollbacks, `contexts` (seed data only in non-prod) and checksums/locking | Flyway (simpler, but rollback is paid and there are no contexts); YAML/XML changelogs (DB-agnostic, but harder to review) |
| D3 | `openapi-generator` → interfaces only; controllers implement them | Spec stays the source of truth; compile error if code drifts from the contract | Code-first springdoc annotations (contract becomes a by-product) |
| D4 | Domain is framework-free; JPA entity separate from domain model | "Infra must not leak into domain/service"; testable without Spring | Annotate the domain with JPA (less code, but leaks persistence) |
| D5 | Dynamic filtering with JPA `Specification` | Composable, type-safe, avoids N query methods | QueryDSL (extra codegen); native SQL (less maintainable) |
| D6 | Summary aggregated with SQL `GROUP BY` | Scales with data; meets p95 | Load all rows and aggregate in Java (O(n) memory) |
| D7 | Errors as RFC 7807 `ProblemDetail` | Standard, built into Spring 6, front-end friendly | Custom error envelope |
| D8 | Offset pagination (`page`,`size`), size capped at 100 | Matches the brief; the dashboard needs page numbers | Keyset/cursor (better at deep pages; future work) |
| D9 | Sort format `field,direction`, whitelisted fields, **default `effectiveDate,desc`** | Spring convention; the whitelist prevents arbitrary column sorts; newest first is the natural dashboard view | `field.desc` as on the slide |
| D10 | Caffeine local cache for **summary only**, evicted on write (after commit) + 60 s TTL. Summary includes `flaggedCount` so eviction after a flag produces a visible change | Zero infra; easy to reason about. List pages have high key cardinality and are already fast, so caching them adds staleness for little gain | Redis (needed for multi-instance consistency: future); caching list pages |
| D11 | Kafka events published **after commit**; idempotent consumer via a `processed_event` table | No phantom events on rollback; duplicates are harmless. **Known gap:** if the broker is down after the commit, the event is **lost**. The transactional outbox is the production fix | Outbox pattern now (more moving parts); publishing inside the transaction (phantom events) |
| D12 | Testcontainers for ITs, as **singleton containers** (one SQL Server + one Kafka per test JVM, shared by an abstract base class) | Real SQL Server/Kafka, same Liquibase changelog as runtime; a cold SQL Server start takes 20–40 s, so it should only happen once | H2 (dialect differences hide bugs); one container per test class (slow) |
| D13 | Caching **and** Kafka implemented as **required** scope, with a live demo | They exercise the hardest BFF concerns (stale data, invalidation, at-least-once delivery, idempotency) | Skip them, as the brief allows |
| D14 | **Hand-written mappers** (no MapStruct) | Few types; no annotation-processor risk on Java 25; mappings are explicit and easy to review | MapStruct (less boilerplate, but one more processor to keep compatible) |
| D15 | `Region` and `Currency` are **enums** in the spec and the domain; stored as `VARCHAR` with `CHECK` constraints | Brief types them as String, but they're closed sets: enums give free validation in the API (400 on bad values), typed filters and Swagger dropdowns. The column stays a string, so adding a value is a migration + enum change | Free-text strings (no validation; typos become empty results) |
| D16 | **Optimistic locking**: technical `version` column on `policy` (beyond the 14 business fields). Flagging uses a **single conditional UPDATE** (`… SET flagged_for_review = 1, version = version + 1, updated_at = … WHERE id IN (…) AND flagged_for_review = 0`); the consumer updates via the entity with `@Version` | Flag and consumer can hit the same row at once. The conditional UPDATE is atomic and tells us exactly which rows were *newly* flagged (only those get events). In the consumer, an `OptimisticLockException` is retried by the Kafka error handler | Pessimistic locks (contention); no locking (lost updates) |
| D17 | Status-change consumer rules: an **explicit transition table**, ordering by **partition key** | See A9. Keying events by `policyId` gives per-policy ordering, so there's no extra "last status change" column. Terminal states protect against regressions | Timestamp comparison against `updatedAt` (wrong: `updatedAt` also moves on flag, so valid events would be rejected as stale) |
| D18 | List filters accept **multiple values** (`?status=ACTIVE&status=PENDING`), likewise `lineOfBusiness` and `region` | Dashboard filters are multi-select; repeated query params are the OpenAPI default (`explode: true`) | Single value per filter (forces N calls from the front end) |
| D19 | `PolicySummary` includes a `flaggedCount` field (count of policies with `flaggedForReview = true`) | Without it, evicting the summary cache after a flag operation produces no visible change — the recomputed summary would be identical, making cache invalidation pointless | Omit it (simpler schema, but cache demo becomes meaningless) |

## Assumptions

- **A1** "Expiring soon" = `status = ACTIVE` and `expiryDate` within the next `expiringWithinDays` days. Default **30**, bounded **1–365** (anything else is a 400).
- **A2** Flagging is **idempotent** and partial-success: HTTP 200 with three lists: `flaggedIds` (newly flagged), `alreadyFlaggedIds` (already flagged, no change) and `notFoundIds`. **Events are published only for `flaggedIds`**, so downstream never sees no-op changes. 1–100 IDs per request (typed as a `List`; **duplicates → 400**, validated in the service layer). Optional `reason` (max 500 chars), carried into the event.
- **A3** An all-unknown request still returns 200 (with everything in `notFoundIds`). A 404 is reserved for single-resource GETs.
- **A4** Premium totals by LoB are grouped **per currency** (no FX conversion. A real BFF would get rates from a downstream service).
- **A5** Free-text `q`: case-insensitive "contains" across policyNumber, policyholderName and underwriter, **2–100 chars**.
- **A6** 8 APAC regions: SINGAPORE, HONG_KONG, AUSTRALIA, JAPAN, THAILAND, MALAYSIA, INDONESIA, PHILIPPINES. Currency is one of the brief's six (USD, SGD, HKD, AUD, JPY, THB). The seed uses the local currency where it exists (SG→SGD, HK→HKD, AU→AUD, JP→JPY, TH→THB); **MY, ID and PH use USD**, since their local currencies aren't in the brief's list. ~10% of the other regions' policies are also in USD (common for Marine and cross-border cover).
- **A7** No authentication; it would sit at the API gateway (future work).
- **A8** `effectiveDateFrom` / `effectiveDateTo` are inclusive; `from > to` → 400.
- **A9** Status-change consumer:
  - Allowed transitions: `PENDING → ACTIVE | CANCELLED`, `ACTIVE → EXPIRED | CANCELLED`. `EXPIRED` and `CANCELLED` are terminal.
  - Same status as current → treated as a no-op success (recorded as processed, no update).
  - Invalid transition or unknown policy → **not retried**; sent to the DLT with the reason in a header.
  - Malformed payload → DLT (non-retryable).
  - Transient errors (DB down, optimistic-lock conflict) → retried 3× with backoff, then the DLT.
  - On success: update status, bump `updatedAt` and `version`, record `eventId` in `processed_event` (same transaction), **evict the summary cache after commit**.

## Deliberately not built (and why)

- Authentication / authorisation: a gateway concern; out of scope for a BFF take-home.
- Transactional outbox: after-commit publish is acceptable for this scope. The loss window is documented in D11 and `docs/EVENTS.md`.
- Distributed cache: single instance in scope; Redis is the path for multiple instances.
- Keyset pagination: not needed at this data size; documented as a scale path.
- Out-of-order protection beyond per-key ordering (event version numbers per policy): would need an upstream sequence number.

## Phase 0 review — what Claude proposed and what I decided

| Claude's point | Decision |
|---|---|
| Pick a time budget; cut Kafka UI, DLT, shorten k6, merge phases 5+6 | **Rejected.** Time isn't a constraint here; full scope stays, including the DLT and Kafka UI for the demo |
| Currency for MY/ID/PH | **Accepted** → USD (A6) |
| Consumer rules undefined | **Accepted, decided my way** → transition table + DLT rules (A9). **Rejected** the comparison against `updatedAt` (D17) |
| No optimistic locking | **Accepted, extended** → `version` column + conditional bulk UPDATE (D16) |
| Mapping choice | **Accepted** → hand-written (D14) |
| `alreadyFlaggedIds`; events only for newly flagged | **Accepted** (A2) |
| Bound `days` to 1–365 | **Accepted** (A1) |
| State the after-commit loss risk explicitly | **Accepted** (D11) |
| Singleton containers | **Accepted** (D12) |
| Region as enum | **Accepted**, and also applied to Currency (D15) |
| Codegen spike on Java 25 in phase 1 | **Accepted** → phase 1 verifies the toolchain first |
| Multi-value filters, default sort, `q` max 100 | **Accepted** (D18, D9, A5) |
| Kafka events documented outside OpenAPI | **Accepted** → `docs/EVENTS.md` |
| Dropped `reason` from the flag request | **Overrode** → kept as optional; it's useful context in the event (A2) |

## Shortcuts taken

- _Fill in as you go._

## With more time I would

- _Fill in at the end._
