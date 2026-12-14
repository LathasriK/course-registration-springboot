# Spring Boot REST migration: discovery findings and plan

Status: **historical record.** Proposal written before any implementation change; Q1–Q3 approved by the candidate on 2026-12-13 ("go with your recommendations..") and implemented. The current contract and design are in TECHNICAL_DESIGN.md and DECISIONS.md (D14–D19). Differences from this proposal: the enroll response has no `waitlistPosition` (D19: it would need a second, possibly stale read); a dedicated `snapshot(offeringId)` service method is used for GET offering checks; `HttpConcurrencyTest` uses 3 repetitions per scenario; the failure-to-500 check (A16) uses a mocked service in `@WebMvcTest` while the state-intact part is T27 on the real store.

## 1. Baseline (actual, agent-run)

- Command: `export JAVA_HOME=$(/usr/libexec/java_home -v 17)` (JBR 17.0.14), `mvn -B clean test` (Maven 3.10.2).
- Result: **Tests run: 61, Failures: 0, Errors: 0, Skipped: 0, BUILD SUCCESS.** DomainTest 10, RegistrationStateTest 8, RegistrationServiceSetupTest 4, EnrollTest 15, DropAndPromotionTest 20, ConcurrencyTest 4. Matches the plain Java project's recorded result.
- ASSESSMENT.pdf (2 pages) read directly; ASSESSMENT.txt matches it.

## 2. Findings

### Reusable as-is (no logic change planned)
`RegistrationService` (lock + check-and-act), `RegistrationState` (immutable state, invariants, `Draft`), `CourseOffering`, `Learner`, `EnrollmentStatus`, `DropResult`, `EligibilityUpdateResult`, `RegistrationSnapshot`, all 6 test classes. None of them depend on anything Spring would replace. They are plain Java, so they stay framework-free and are wired in through a `@Bean` method.

### Defects / inconsistencies found
| # | Finding | Impact | Proposed action |
|---|---|---|---|
| F1 | **No supported Spring Boot 3.x exists today.** 3.5.x is the last 3.x line; its open-source support ended 2026-06-30 (last OSS patch 3.5.16, 2026-06-25). Maven Central's latest is 4.2.0; 4.0.x/4.1.x/4.2.x are the supported lines and all run on Java 17. | The brief asks for a "compatible, supported Spring Boot 3.x" — both can't hold. | **Decision Q1.** |
| F2 | The brief asks for a **repository layer**; approved **D13** removed the repository interface because the service owns the lock and the state reference. | Splitting state and lock across two beans carelessly would break atomicity. | **Decision Q2.** |
| F3 | Proposed endpoints have **no way to change eligibility**, yet skip-and-retain (D02) and promote-on-regain (D11) can only be shown by changing eligibility after a learner is waitlisted (an ineligible learner can never join the queue). | The end-to-end HTTP demo could not show AC4 behaviour. | **Decision Q3.** |
| F4 | `RegistrationSnapshot` has no eligibility per waiting learner. | GET waitlist could not show who would be skipped. | Add an eligibility view to the snapshot (additive, read-only). |
| F5 | DECISIONS.md has a blank line inside the table, so D11–D13 do not render as table rows. | Cosmetic. | Fix during doc update. |
| F6 | README / TECHNICAL_DESIGN say "no network API"; `Main` CLI demo and jar manifest; AI_USAGE header says "implementation pending". | Stale once REST is added. | Update in step 12. |
| F7 | Candidate independent review section in AI_USAGE.md is still empty (inherited). | Submission readiness. | Candidate action; flagged, not filled by agent. |

No behavioural defect was found in the business logic. No existing behaviour contradicts the PDF or the approved decisions.

### Scope check against the PDF
The PDF says a "small service or command-line prototype with an in-memory store is sufficient" and asks to prioritise correctness over "extra infrastructure". A Spring Boot REST layer is allowed (it is a service, no database, no deployment) but it is an extension beyond the minimal fallback; the docs will say it was the candidate's choice and keep the core logic framework-free.

## 3. Target architecture

```
org.example.registration                 (existing, unchanged package; tests keep package-private access)
  CourseRegistrationApplication          @SpringBootApplication entry point (new)
  RegistrationService, RegistrationState, records, results   (existing, no Spring annotations)
org.example.registration.config          RegistrationProperties (@ConfigurationProperties, validated), RegistrationConfiguration (@Bean wiring + seed)
org.example.registration.api             RegistrationController, ApiExceptionHandler (@RestControllerAdvice), OutcomeMapper (business result -> HTTP status)
org.example.registration.api.dto         EnrollmentRequest, EligibilityRequest, EnrollmentResponse, DropResponse, EligibilityResponse, OfferingResponse, WaitlistResponse
```

- Constructor injection only. HTTP status mapping lives only in `api`. Domain/service throw no HTTP exceptions.
- `Main` CLI demo removed (one entry point); its scenario becomes the cURL demo and a MockMvc walkthrough test.
- Concurrency: unchanged strategy. Tomcat threads call the singleton service; the existing per-service monitor makes every operation one check-and-act on an immutable state swapped by one reference write (D08, D12). Read APIs take one snapshot under the lock and map DTOs outside it, so a response never mixes two states. No `@Transactional`, no reliance on concurrent collections. An unexpected exception (invariant failure) returns 500 and leaves the old state published.

## 4. Spring Boot version (Q1)

| Option | For | Against |
|---|---|---|
| **A. 3.5.16 (recommended)** | Honours the brief's explicit 3.x requirement; mature, widely known; Java 17 baseline; minimal API churn (Jackson 2, classic starters, `@AutoConfigureMockMvc`). | Out of open-source support since 2026-06-30: no further free security patches. Acceptable for an in-memory assessment app that is never deployed; documented as a limitation. |
| B. 4.1.x (latest 4.1 patch) | Supported (OSS until mid-2027 per secondary sources); Java 17 baseline. | Not 3.x; Boot 4 modular starters and Jackson 3 changes; deviates from the brief's stack. |

Dependencies (either option): `spring-boot-starter-web`, `spring-boot-starter-validation`, test: `spring-boot-starter-test` (JUnit 5, MockMvc, AssertJ). Nothing else. JUnit version then comes from the Boot BOM; plugin versions from the Boot parent. `artifactId` → `course-registration-springboot`.

## 5. Repository layer (Q2)

- **A. Thin in-memory store (recommended).** `InMemoryRegistrationStore` owns the lock and the `RegistrationState` reference and exposes two methods: `read()` (snapshot under lock) and `update(Function<RegistrationState, Transition<T>>)` (runs the whole check-and-act under the lock, publishes the new state, returns the result). `RegistrationService` keeps its validation and `fillVacancies` code verbatim; only the `synchronized` blocks move into `update`. The lock and the state never separate, so atomicity is unchanged. Records new decision D14, superseding the repository part of D13.
- B. Keep D13: no repository class; `RegistrationState` is documented as the in-memory store. Zero change to working code, but the architecture lacks the repository layer the brief lists.

## 6. REST API contract

Base: `/api/offerings/{offeringId}`. JSON only. IDs are exact, case-sensitive strings.
Validation (HTTP layer): `learnerId` non-blank, max 64 chars; `eligible` required boolean; unknown JSON fields rejected; offering id in path must match the configured offering.

| Method & path | Body | Success | Business outcome codes → HTTP |
|---|---|---|---|
| `POST /api/offerings/{offeringId}/enrollments` | `{"learnerId":"ana"}` | `ENROLLED` → **201**; `WAITLISTED` → **202** | `ALREADY_ENROLLED`, `ALREADY_WAITLISTED` → **409**; `PREREQUISITE_NOT_MET` → **422**; `LEARNER_NOT_FOUND`, `OFFERING_NOT_FOUND` → **404**; blank/invalid → **400** `VALIDATION_FAILED` |
| `DELETE /api/offerings/{offeringId}/enrollments/{learnerId}` | none | `DROPPED` → **200** with promoted list | `NOT_ENROLLED` (repeat drop, waitlisted, never enrolled) → **409**; not found → **404** |
| `GET /api/offerings/{offeringId}` | none | **200** | `OFFERING_NOT_FOUND` → **404** |
| `GET /api/offerings/{offeringId}/waitlist` | none | **200** | `OFFERING_NOT_FOUND` → **404** |
| `PUT /api/offerings/{offeringId}/learners/{learnerId}/eligibility` (Q3) | `{"eligible":true}` | `UPDATED` → **200** with promoted list | not found → **404** |

Other errors: malformed JSON `MALFORMED_REQUEST` 400; wrong media type 415; wrong method 405; unknown path 404; unexpected failure `INTERNAL_ERROR` 500 (no stack trace in body).

Duplicate requests: never create a second record; return 409 with the current status so a client retry is clearly identifiable and harmless. Repeated drop: 409 `NOT_ENROLLED`, nobody promoted, state unchanged.

### Success bodies
```json
// POST enroll -> 201 / 202
{"offeringId":"CS101-F26","learnerId":"cara","outcome":"WAITLISTED","waitlistPosition":1}
// DELETE -> 200
{"offeringId":"CS101-F26","learnerId":"ana","outcome":"DROPPED","promoted":["dev"]}
// PUT eligibility -> 200
{"offeringId":"CS101-F26","learnerId":"cara","eligible":true,"outcome":"UPDATED","promoted":[]}
// GET offering -> 200
{"offeringId":"CS101-F26","capacity":2,"enrolledCount":2,"availableSeats":0,"enrolled":["ben","dev"],"waitlistSize":1}
// GET waitlist -> 200   (position is 1-based, front of queue = 1; skipped ineligible learners keep their position)
{"offeringId":"CS101-F26","entries":[{"position":1,"learnerId":"cara","eligible":false}]}
```
`waitlistPosition` is the position at the moment of the response; it can change as others are promoted.

### Error body (one format for every error: RFC 9457 Problem Details, built into Spring)
```json
{"type":"about:blank","title":"Conflict","status":409,"detail":"Learner ana is already enrolled in CS101-F26",
 "instance":"/api/offerings/CS101-F26/enrollments","code":"ALREADY_ENROLLED","errors":[]}
```
`code` is the stable machine-readable outcome; `errors` lists field violations for `VALIDATION_FAILED`.

## 7. Seed data (deterministic, from `application.yml`)
Offering `CS101-F26`, capacity 2. Learners: `ana`, `ben`, `cara`, `dev` eligible; `eli` not eligible (same as the existing demo). State resets on restart. Properties are validated at startup (positive capacity, unique non-blank ids), reusing the existing fail-fast constructors.

## 8. Tests to add (existing 61 kept unchanged)
- `ApplicationStartupTest`: context loads, seed matches config.
- `RegistrationControllerTest` (MockMvc, fresh context per test): enroll 201, full → 202, duplicates 409 (both paths), prerequisite 422, drop + FIFO promotion, skip-and-retain via eligibility endpoint, invalid/unknown ids 400/404, malformed JSON/unknown fields/wrong media type, repeated drop 409, GET offering and waitlist shapes, error body format. Each mutating test also asserts state via GET.
- `HttpConcurrencyTest` (`RANDOM_PORT`, JDK `HttpClient`, no new dependency): last-seat race, duplicate-request race, drops racing enrollments; assert invariants on every read.
- Failure handling: invariant-failure → 500 with old state intact (via a test-only bean that throws inside the store's `update`, if Q2-A; else state-level evidence as today).
- `WalkthroughTest`: the former `Main` scenario over MockMvc.
Then: full `mvn clean test` compared with the 61 baseline; `mvn spring-boot:run` + scripted cURL walkthrough with captured output.

## 9. Increments (each: tests first, run, update HANDOVER + AI_USAGE)
4 pom → 5 app entry + config/seed → 6 service/store integration (Q2) → 7 controller + DTOs → 8 validation + exception handler → 9 MockMvc tests → 10 HTTP concurrency + regression → 11 cURL demo → 12 docs (all listed, incl. IntelliJ run config) → 13 engineering review → 14 submission readiness (candidate runs tests independently).
