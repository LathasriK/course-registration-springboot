# Technical Design Specification

Status: matches the code in `src/` of the Spring Boot REST copy as of 2026-12-13. Java 17, Maven, Spring Boot 3.5.16 (Spring Web, Bean Validation), JUnit 5, Spring Boot Test, MockMvc. One course offering, one JVM, in-memory state. Decisions referenced as Dnn are in DECISIONS.md.

## 0. Why Spring Boot
The PDF accepts a small in-memory service or CLI. The plain Java build already meets the acceptance criteria and remains the reference submission in its own folder. The candidate asked for this copy to show the same slice behind a real HTTP interface: request validation, status codes and concurrent requests through a web server. Spring Boot gives that with three starters and no infrastructure. To keep the change proportionate, the business rules stay in framework-free classes; Spring only wires them and adapts HTTP.

## 1. Architecture and service boundary

```
HTTP ──> api.RegistrationController ──> RegistrationService ──> InMemoryRegistrationStore ──> RegistrationState (immutable)
          (DTOs, validation,              (business rules,         (repository: lock + the        (data + invariants)
           OutcomeMapper,                  no Spring/HTTP)          single state reference)
           ApiExceptionHandler)
config.RegistrationConfiguration builds the store and service from config.RegistrationProperties (application.yml)
```

| Layer / type | Package | Role |
|---|---|---|
| `CourseRegistrationApplication` | `org.example.registration` | Spring Boot entry point |
| `RegistrationController` | `.api` | 5 endpoints; one service call per request; builds DTOs from immutable results. No state, no rules |
| `OutcomeMapper` | `.api` | The only business-outcome → HTTP status mapping (D17) |
| `ApiExceptionHandler` | `.api` | `@RestControllerAdvice`; every error as Problem Details + `code` + `errors` |
| `dto.*` | `.api.dto` | Request records (with Bean Validation) and response records |
| `RegistrationProperties`, `RegistrationConfiguration` | `.config` | Validated config binding; `@Bean` wiring by constructor (D18) |
| `RegistrationService` | `org.example.registration` | Business service: `enroll`, `drop`, `updateEligibility`, `snapshot`. Same rules as the plain Java build |
| `InMemoryRegistrationStore` | same | Repository and data store: owns the lock and the current `RegistrationState` (D14) |
| `RegistrationState` (+ `Draft`) | same, package-private | Immutable state; invariants checked on construction (D12) |
| `CourseOffering`, `Learner`, `EnrollmentStatus`, `DropResult`, `EligibilityUpdateResult`, `RegistrationSnapshot` | same | Domain records and explicit results |

Domain, service and store have no Spring or HTTP imports; they are created by `@Bean` methods, so constructor injection is used throughout and the original 61 tests run them without Spring.

## 2. Service API

```java
RegistrationService(InMemoryRegistrationStore store)
RegistrationService(CourseOffering offering, Collection<Learner> learners)            // convenience: new store
EnrollmentStatus        enroll(String learnerId, String offeringId)
DropResult              drop(String learnerId, String offeringId)                       // status + promoted ids
EligibilityUpdateResult updateEligibility(String learnerId, boolean eligible)
EligibilityUpdateResult updateEligibility(String learnerId, String offeringId, boolean eligible)  // REST path
RegistrationSnapshot    snapshot()
Optional<RegistrationSnapshot> snapshot(String offeringId)
```

| Operation | Results (checked in this order) |
|---|---|
| enroll | INVALID_REQUEST → OFFERING_NOT_FOUND → LEARNER_NOT_FOUND → ALREADY_ENROLLED → ALREADY_WAITLISTED → PREREQUISITE_NOT_MET → ENROLLED or WAITLISTED |
| drop | INVALID_REQUEST → OFFERING_NOT_FOUND → LEARNER_NOT_FOUND → NOT_ENROLLED (includes waitlisted and already dropped) → DROPPED |
| updateEligibility | INVALID_REQUEST → (OFFERING_NOT_FOUND, REST overload) → LEARNER_NOT_FOUND → UPDATED |

Expected business failures are results, never exceptions, and never change state. Invalid configuration throws at startup. IDs are compared exactly. `RegistrationSnapshot` also lists the waiting learners who are currently ineligible, so the waitlist API can show who would be skipped.

## 3. REST API contract

Base path `/api/offerings/{offeringId}`; JSON in and out (`application/json`; errors `application/problem+json`). The offering id must equal the configured one (`CS101-F26` by default) or the response is 404 `OFFERING_NOT_FOUND`.

**Validation (D19):** `learnerId` (body or path) and `offeringId` non-blank, at most 64 characters; `eligible` required JSON boolean; unknown fields, wrong JSON types (e.g. `"yes"` for a boolean) and syntactically invalid JSON are rejected. Validation happens before the service is called, so a 400 never changes state.

| Endpoint | Request | Success | Errors |
|---|---|---|---|
| `POST /enrollments` | `{"learnerId":"ana"}` | 201 `ENROLLED`; 202 `WAITLISTED` | 409 `ALREADY_ENROLLED`, 409 `ALREADY_WAITLISTED`, 422 `PREREQUISITE_NOT_MET`, 404 `LEARNER_NOT_FOUND` / `OFFERING_NOT_FOUND`, 400 |
| `DELETE /enrollments/{learnerId}` | none | 200 `DROPPED`, `promoted` in promotion order | 409 `NOT_ENROLLED`, 404, 400 |
| `PUT /learners/{learnerId}/eligibility` | `{"eligible":false}` | 200 `UPDATED`, `promoted` (D11) | 404, 400 |
| `GET /` (the offering) | none | 200 | 404 |
| `GET /waitlist` | none | 200 | 404 |

Other: 400 `VALIDATION_FAILED` (with `errors[]`), 400 `MALFORMED_REQUEST`, 415 `UNSUPPORTED_MEDIA_TYPE`, 405 `METHOD_NOT_ALLOWED`, 404 `NOT_FOUND` (unknown path), 500 `INTERNAL_ERROR` (generic detail, no stack trace).

**Duplicate requests** never create a second record: a repeated enroll returns 409 with `ALREADY_ENROLLED` or `ALREADY_WAITLISTED`, the learner keeps their seat or queue position, and retrying is harmless. **Drops**: a repeated drop, a drop by a waitlisted learner or by one who never enrolled returns 409 `NOT_ENROLLED`; nobody is promoted and nothing changes. **Waitlist position** is 1-based, 1 = front, in the order requests were accepted under the lock. Skipped ineligible learners keep their position (`eligible:false` in the response). Positions are a snapshot: they shift as learners ahead are promoted. The enroll response does not carry a position (D19).

Examples (actual responses from docs/DEMO_OUTPUT.txt):
```
POST /api/offerings/CS101-F26/enrollments {"learnerId":"cara"}            -> 202
{"offeringId":"CS101-F26","learnerId":"cara","outcome":"WAITLISTED"}

DELETE /api/offerings/CS101-F26/enrollments/ana                            -> 200
{"offeringId":"CS101-F26","learnerId":"ana","outcome":"DROPPED","promoted":["dev"]}

PUT /api/offerings/CS101-F26/learners/cara/eligibility {"eligible":false}  -> 200
{"offeringId":"CS101-F26","learnerId":"cara","eligible":false,"outcome":"UPDATED","promoted":[]}

GET /api/offerings/CS101-F26                                               -> 200
{"offeringId":"CS101-F26","capacity":2,"enrolledCount":2,"availableSeats":0,"enrolled":["ana","ben"],"waitlistSize":2}

GET /api/offerings/CS101-F26/waitlist                                      -> 200
{"offeringId":"CS101-F26","entries":[{"position":1,"learnerId":"cara","eligible":false},{"position":2,"learnerId":"dev","eligible":true}]}

DELETE /api/offerings/CS101-F26/enrollments/ana   (again)                  -> 409
{"type":"about:blank","title":"Conflict","status":409,"detail":"Learner ana holds no seat in CS101-F26",
 "instance":"/api/offerings/CS101-F26/enrollments/ana","code":"NOT_ENROLLED","errors":[]}

POST ... {"learnerId":" "}                                                 -> 400
{..."status":400,"detail":"Request failed validation","code":"VALIDATION_FAILED","errors":[{"field":"learnerId","message":"must not be blank"}]}
```

**Initialization (D18):** `application.yml` defines offering `CS101-F26`, capacity 2, learners `ana`, `ben`, `cara`, `dev` (eligible) and `eli` (not eligible). Properties are validated at startup (non-blank ids, positive capacity, at least one learner); duplicate ids fail in the store constructor. Every start begins empty; there is no reset or seed API.

## 4. Data
- Learners: map keyed by id. Eligibility changes replace the immutable `Learner` record.
- Enrolled: insertion-ordered set of learner ids. Waitlist: insertion-ordered set (D10); iteration order is queue order; O(1) duplicate check.
- Published collections are unmodifiable copies; snapshots copy again.

## 5. Invariants (checked in the `RegistrationState` constructor)
1. Enrolled count ≤ capacity.
2. No learner is both enrolled and waitlisted; sets prevent duplicates within each.
3. Every enrolled or waitlisted id is a known learner.
4. No vacant seat while an eligible learner is waiting (D11).

## 6. Waitlist promotion rule
One private method, `fillVacancies`, used by `drop` and `updateEligibility`: walk the waitlist once from the front while a seat is free; if the learner is currently eligible, move them into a seat; otherwise skip them and leave them in place. Consequences: skipped learners keep priority (D02); triggers are a successful drop (D06) and an eligibility update (D11); one pass, so an all-ineligible queue cannot loop; because invariant 4 always holds, `enroll` can admit a newcomer to a free seat without jumping the queue; an enrolled learner who becomes ineligible keeps the seat; a dropped learner may re-enroll as a new request (D03).

## 7. Concurrency and atomicity
- **Boundary:** `InMemoryRegistrationStore` has one private monitor guarding its single `RegistrationState` field. `update(function)` runs the whole check-and-act (validation, draft edits, promotion, invariant checks) inside `synchronized (lock)`, then publishes the new state with one reference assignment. `read(function)` takes a snapshot under the same lock. Lock and state live in one object, so no caller can reach the state without the lock (D14).
- **What does *not* provide atomicity:** the Spring singleton scope only means there is one store; Tomcat calls it from many threads at once. No `@Transactional` is used (it has no effect on plain objects without a transaction manager), and no concurrent collections are relied on. The monitor is the only synchronization boundary.
- **Guarantees:** capacity can't be exceeded and duplicates can't be created because the check and the write happen in one locked step (H01, H02, T16, T17). A learner can't be both enrolled and waitlisted (invariant 2, checked on every publish). Drop and promotion are one `update` call, so no reader or writer sees the seat free between them (H03, T18). Eligibility updates go through the same lock and the same promotion rule (T26). The GET endpoints each take one snapshot under the lock and build DTOs from it afterwards, so a response never mixes two states.
- **Failure:** if anything throws inside `update` (including an invariant check in `publish`), the assignment is skipped and the previous state stays published; the monitor is released by `synchronized`. The API returns 500 `INTERNAL_ERROR` (T27, A16).
- **Cost:** O(n) copy per write and fully serialized writes. Fine for one bounded offering; the controller holds no lock and DTO building happens outside it.
- Single JVM only: two application instances would each have their own state (LIMITATIONS).

## 8. Assumptions and tradeoffs
- Prerequisite is a boolean per learner, set in config and changed through the eligibility endpoint; no policy engine.
- Learners and capacity are fixed at startup; no learner registration or capacity API.
- A waitlisted learner cannot leave the queue (`drop` returns NOT_ENROLLED).
- A re-request by a waitlisted learner who became ineligible returns ALREADY_WAITLISTED (duplicate check precedes eligibility).
- Duplicates return 409 instead of an idempotent 200 so the client can tell nothing changed (D17).

## 9. Verification
Tests and traceability: TEST_PLAN.md. Actual run results: HANDOVER.md and AI_USAGE.md. Live HTTP run: DEMO_OUTPUT.txt.
